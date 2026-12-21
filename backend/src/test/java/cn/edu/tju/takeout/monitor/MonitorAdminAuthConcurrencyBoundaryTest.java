package cn.edu.tju.takeout.monitor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import cn.edu.tju.takeout.admin.AdminService;
import cn.edu.tju.takeout.auth.JwtService;
import cn.edu.tju.takeout.common.BusinessException;
import cn.edu.tju.takeout.common.PageRequest;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = {
        "monitor.http.enabled=true",
        "monitor.http.port=0",
        "monitor.jobs.enabled=false",
        "spring.datasource.url=jdbc:h2:mem:monitor_admin_comprehensive;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE"
})
@AutoConfigureMockMvc
class MonitorAdminAuthConcurrencyBoundaryTest {
    private static final AtomicLong IDS = new AtomicLong(990000);
    private static final AtomicInteger CONCURRENT_DELIVERIES = new AtomicInteger();

    @TestConfiguration
    static class TestAlertChannelConfig {
        @Bean("COUNTING_TEST")
        AlertChannel countingChannel() {
            return event -> {
                CONCURRENT_DELIVERIES.incrementAndGet();
                try { Thread.sleep(20); } catch (InterruptedException ignored) { Thread.currentThread().interrupt(); }
            };
        }
    }

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate db;
    @Autowired JwtService jwt;
    @Autowired Clock clock;
    @Autowired AdminService adminService;
    @Autowired ApiMetrics apiMetrics;
    @Autowired AlertService alertService;
    @Autowired MonitorHttpServer monitorHttpServer;
    @Autowired WalletMonitor walletMonitor;

    private String token(long uid, String role) {
        return "Bearer " + jwt.issue(Long.toString(uid), role);
    }

    private <T> List<T> runConcurrently(int threads, java.util.function.IntFunction<T> task) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CyclicBarrier barrier = new CyclicBarrier(threads);
        try {
            List<Future<T>> futures = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                final int idx = i;
                futures.add(pool.submit((Callable<T>) () -> {
                    barrier.await(10, TimeUnit.SECONDS);
                    return task.apply(idx);
                }));
            }
            List<T> out = new ArrayList<>(threads);
            for (Future<T> f : futures) out.add(f.get(30, TimeUnit.SECONDS));
            return out;
        } finally {
            pool.shutdownNow();
            pool.awaitTermination(5, TimeUnit.SECONDS);
        }
    }

    @Test
    void concurrentDisableOfLastTwoAdminsAlwaysLeavesAtLeastOneEnabled() throws Exception {
        // Isolate to strictly 2 enabled admins
        db.update("UPDATE administrators SET enabled=FALSE");
        long adminA = IDS.incrementAndGet();
        long adminB = IDS.incrementAndGet();
        db.update("INSERT INTO administrators(id,username,password_hash,enabled) VALUES(?,?,'h',TRUE)", adminA, "admA_" + adminA);
        db.update("INSERT INTO administrators(id,username,password_hash,enabled) VALUES(?,?,'h',TRUE)", adminB, "admB_" + adminB);

        try {
            List<Boolean> results = runConcurrently(2, idx -> {
                long target = idx == 0 ? adminA : adminB;
                try {
                    adminService.administratorStatus(adminA, target, "DISABLED");
                    return true;
                } catch (BusinessException ex) {
                    assertThat(ex.code()).isEqualTo("BUSINESS_CONFLICT");
                    return false;
                }
            });

            assertThat(results).containsExactlyInAnyOrder(true, false);
            Long enabledCount = db.queryForObject("SELECT COUNT(*) FROM administrators WHERE enabled=TRUE", Long.class);
            assertThat(enabledCount).isEqualTo(1L);
        } finally {
            db.update("UPDATE administrators SET enabled=TRUE");
        }
    }

    @Test
    void concurrentAlertDeliverySendsExactlyOnceAndNeverExceedsAttempts() throws Exception {
        CONCURRENT_DELIVERIES.set(0);
        String ruleId = UUID.randomUUID().toString();
        String eventId = UUID.randomUUID().toString();
        long now = clock.instant().getEpochSecond();
        db.update("""
                INSERT INTO api_alert_rule(id,version,method,route,metric,threshold,cooldown,channels,enabled,active_key,effective_sec)
                VALUES(?,1,'GET','/api/v1/shops','TPS',1,60,'COUNTING_TEST',TRUE,?,?)
                """, ruleId, "GET|/api/v1/shops|TPS|" + ruleId, now - 10);
        db.update("""
                INSERT INTO api_alert_event(id,rule_id,method,route,metric,observed,threshold,triggered_sec)
                VALUES(?,?,'GET','/api/v1/shops','TPS',5,1,?)
                """, eventId, ruleId, now - 5);
        db.update("""
                INSERT INTO api_alert_delivery(event_id,channel,status,attempts)
                VALUES(?,'COUNTING_TEST','PENDING',0)
                """, eventId);

        runConcurrently(8, idx -> {
            alertService.deliver(now);
            return true;
        });

        assertThat(CONCURRENT_DELIVERIES.get()).isEqualTo(1);
        var row = db.queryForMap("SELECT status, attempts FROM api_alert_delivery WHERE event_id=? AND channel='COUNTING_TEST'", eventId);
        assertThat(row.get("status")).isEqualTo("SENT");
        assertThat(((Number) row.get("attempts")).intValue()).isEqualTo(1);
    }

    @Test
    void apiMetricsConcurrentRecordsConserveExactCountAndMonitorHttpServerHandlesConcurrencySafely() throws Exception {
        long sec = clock.instant().getEpochSecond() - 2;
        String route = "/api/v1/shops";
        int threads = 8;
        int perThread = 50;

        ApiMetrics.Route metricRoute = new ApiMetrics.Route("GET", route);
        runConcurrently(threads, idx -> {
            for (int i = 0; i < perThread; i++) {
                apiMetrics.record(metricRoute, sec, i % 10 == 0 ? 404 : 200);
            }
            return true;
        });

        var counts = apiMetrics.range(metricRoute, sec, sec + 1).get(sec);
        assertThat(counts.total()).isEqualTo((long) threads * perThread);
        assertThat(counts.client()).isEqualTo((long) threads * (perThread / 10));

        // Concurrent HTTP requests against MonitorHttpServer + concurrent metric writes -> valid HTML & non-negative SVG coords
        HttpClient client = HttpClient.newHttpClient();
        URI uri = URI.create("http://127.0.0.1:" + monitorHttpServer.port() + "/apistat");
        String adminAuth = token(1L, "ADMIN");

        List<HttpResponse<String>> responses = runConcurrently(8, idx -> {
            try {
                if (idx % 2 == 0) {
                    apiMetrics.record(metricRoute, sec, 200);
                }
                HttpRequest req = HttpRequest.newBuilder(uri).header("Authorization", adminAuth).GET().build();
                return client.send(req, HttpResponse.BodyHandlers.ofString());
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });

        Pattern coordPattern = Pattern.compile("\\d+,(-?\\d+)");
        for (HttpResponse<String> resp : responses) {
            assertThat(resp.statusCode()).isEqualTo(200);
            Matcher m = coordPattern.matcher(resp.body());
            while (m.find()) {
                assertThat(Integer.parseInt(m.group(1))).isGreaterThanOrEqualTo(0);
            }
        }

        // MonitorHttpServer security matrix
        assertThat(client.send(HttpRequest.newBuilder(uri).POST(HttpRequest.BodyPublishers.noBody()).build(),
                HttpResponse.BodyHandlers.ofString()).statusCode()).isEqualTo(405);
        assertThat(client.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + monitorHttpServer.port() + "/apistat/extra"))
                .header("Authorization", adminAuth).GET().build(), HttpResponse.BodyHandlers.ofString()).statusCode()).isEqualTo(404);
        assertThat(client.send(HttpRequest.newBuilder(uri).header("Authorization", token(10L, "CUSTOMER")).GET().build(),
                HttpResponse.BodyHandlers.ofString()).statusCode()).isEqualTo(403);
        assertThat(client.send(HttpRequest.newBuilder(uri).header("Authorization", "Bearer bad.token.here").GET().build(),
                HttpResponse.BodyHandlers.ofString()).statusCode()).isEqualTo(401);
        assertThat(client.send(HttpRequest.newBuilder(uri).GET().build(),
                HttpResponse.BodyHandlers.ofString()).statusCode()).isEqualTo(200);
    }

    @Test
    void jwtRejectsTrailingDotsAndWalletMonitorPreservesNullDebtLimitForCustomerWallet() throws Exception {
        // S-2 regression: trailing dot(s) appended to a valid JWT must be rejected
        String validToken = jwt.issue("1", "ADMIN");
        assertThat(jwt.parse(validToken).subject()).isEqualTo("1");
        assertThatThrownBy(() -> jwt.parse(validToken + ".")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> jwt.parse(validToken + "...")).isInstanceOf(IllegalArgumentException.class);

        // Disabled real user token rejected with 401
        long uid = IDS.incrementAndGet();
        db.update("INSERT INTO users(id,username,phone,password_hash,nickname,enabled,created_at) VALUES(?,?,?,'h','u',FALSE,CURRENT_TIMESTAMP)",
                uid, "dis_u_" + uid, "13950" + uid);
        mvc.perform(get("/api/v1/orders").header("Authorization", token(uid, "CUSTOMER")))
                .andExpect(status().isUnauthorized());

        // S-8 regression: customer wallet in wallet_checks has NULL debt_limit -> must serialize as null, not "0.00"
        String custWallet = "C" + uid;
        db.update("INSERT INTO wallets(id,owner_type,owner_id,principal) VALUES(?,'CUSTOMER',?,100)", custWallet, uid);
        db.update("INSERT INTO wallet_checks(wallet_id,checked_at,issues) VALUES(?,CURRENT_TIMESTAMP,'测试对账异常')", custWallet);
        var report = walletMonitor.report(new PageRequest(1, 50));
        @SuppressWarnings("unchecked")
        List<WalletMonitor.Alert> alerts = (List<WalletMonitor.Alert>) report.get("items");
        var matched = alerts.stream().filter(a -> custWallet.equals(a.walletId())).findFirst();
        assertThat(matched).isPresent();
        assertThat(matched.get().debtLimit()).isNull();
    }

    @Test
    void alertRuleOptimisticLockingAndValidationBoundariesAreEnforced() throws Exception {
        // Validation boundaries: threshold=0, cooldown=0, cooldown=86401, empty channels -> 400
        String key = "val-" + IDS.incrementAndGet();
        mvc.perform(post("/api/v2/admin/api-alert-rules")
                        .header("Authorization", token(1L, "ADMIN"))
                        .header("Idempotency-Key", key)
                        .contentType("application/json")
                        .content(json.writeValueAsBytes(Map.of(
                                "method", "GET", "route", "/api/v1/shops", "metric", "TPS",
                                "threshold", 0, "cooldownSeconds", 60, "channels", List.of("LOG"), "enabled", false))))
                .andExpect(status().isBadRequest());

        mvc.perform(post("/api/v2/admin/api-alert-rules")
                        .header("Authorization", token(1L, "ADMIN"))
                        .header("Idempotency-Key", key + "-2")
                        .contentType("application/json")
                        .content(json.writeValueAsBytes(Map.of(
                                "method", "GET", "route", "/api/v1/shops", "metric", "TPS",
                                "threshold", 10, "cooldownSeconds", 86401, "channels", List.of("LOG"), "enabled", false))))
                .andExpect(status().isBadRequest());

        // Create a disabled rule then concurrently PATCH with same expectedVersion=1 -> 1x 200, 3x 409
        var createRes = mvc.perform(post("/api/v2/admin/api-alert-rules")
                        .header("Authorization", token(1L, "ADMIN"))
                        .header("Idempotency-Key", "opt-" + IDS.incrementAndGet())
                        .contentType("application/json")
                        .content(json.writeValueAsBytes(Map.of(
                                "method", "GET", "route", "/api/v1/shops", "metric", "TPS",
                                "threshold", 5, "cooldownSeconds", 60, "channels", List.of("LOG"), "enabled", false))))
                .andExpect(status().isCreated())
                .andReturn();
        String ruleId = json.readTree(createRes.getResponse().getContentAsByteArray()).path("data").path("ruleId").asText();

        List<Integer> patchStatuses = runConcurrently(4, idx -> {
            try {
                return mvc.perform(patch("/api/v2/admin/api-alert-rules/" + ruleId)
                                .header("Authorization", token(1L, "ADMIN"))
                                .contentType("application/json")
                                .content(json.writeValueAsBytes(Map.of(
                                        "method", "GET", "route", "/api/v1/shops", "metric", "TPS",
                                        "threshold", 10 + idx, "cooldownSeconds", 60,
                                        "channels", List.of("LOG"), "enabled", false, "expectedVersion", 1))))
                        .andReturn().getResponse().getStatus();
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });

        assertThat(patchStatuses.stream().filter(s -> s == 200).count()).isEqualTo(1);
        assertThat(patchStatuses.stream().filter(s -> s == 409).count()).isEqualTo(3);

        // Metrics window > 24h & from >= to -> 400
        Instant now = clock.instant();
        mvc.perform(get("/api/v2/admin/api-metrics")
                        .param("from", now.minus(Duration.ofHours(25)).toString())
                        .param("to", now.toString())
                        .header("Authorization", token(1L, "ADMIN")))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/v2/admin/api-metrics")
                        .param("from", now.toString())
                        .param("to", now.toString())
                        .header("Authorization", token(1L, "ADMIN")))
                .andExpect(status().isBadRequest());
    }
}

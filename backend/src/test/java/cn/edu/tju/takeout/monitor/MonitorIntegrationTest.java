package cn.edu.tju.takeout.monitor;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import cn.edu.tju.takeout.auth.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.*;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import cn.edu.tju.takeout.common.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class MonitorIntegrationTest {
    private static final String BASE = "/api/v2/admin/api-";
    private static final String RULE = """
            {"method":"GET","route":"/api/v1/shops","metric":"TPS","threshold":1,
             "cooldownSeconds":5,"channels":["LOG"],"enabled":true}
            """;
    @Autowired MockMvc mvc;
    @Autowired JwtService jwt;
    @Autowired AccountStatusService accounts;
    @Autowired ObjectMapper mapper;
    @Autowired ApiMetrics metrics;
    @Autowired AlertService alerts;
    @Autowired cn.edu.tju.takeout.admin.RuleAudit audit;
    @Autowired Clock clock;
    @Autowired JdbcTemplate db;
    @Autowired TransactionTemplate tx;

    @Test
    void failedChannelRetriesWithDelayAndStopsAfterThreeAttempts() throws Exception {
        AlertChannel failing = event -> { throw new java.io.IOException(); };
        var service = new AlertService(db, mapper, metrics, clock, audit, tx,
                Map.of("TPS", new TpsMetric()), Map.of("TEST", failing));
        var input = new AlertService.Input("GET", "/api/v1/shops", "TPS", 1, 5, List.of("TEST"), true, null);
        var rule = service.create(1, "retry", input);
        long second = clock.instant().getEpochSecond() + 100;
        var route = new ApiMetrics.Route("GET", "/api/v1/shops");
        metrics.record(route, second, 500);
        metrics.record(route, second, 200);
        service.evaluate(second, second + 1);
        for (int delay : new int[]{1, 2, 11, 21, 31}) service.deliver(second + delay);
        var page = service.events(rule.ruleId(), null, Instant.ofEpochSecond(second + 32), new PageRequest(1, 10));
        var event = (AlertService.Event) ((List<?>) page.get("items")).get(0);
        assertEquals(new AlertService.Delivery("TEST", "FAILED", 3, Instant.ofEpochSecond(second + 21)),
                event.deliveries().get(0));
    }

    @Test
    void fixedWindowsIncludeZerosAndExcludeEnd() {
        long start = 1800000000L;
        var key = new ApiMetrics.Route("GET", "/api/v1/shops");
        for (int offset : new int[]{1, 1, 3, 20}) metrics.record(key, start + offset, 500);
        var result = metrics.query(Instant.ofEpochSecond(start), Instant.ofEpochSecond(start + 20),
                key.method(), key.route(), 10, new PageRequest(1, 20));
        var rows = (List<?>) result.get("items");
        assertEquals(2, rows.size());
        assertEquals(0, ((ApiMetrics.Bucket) rows.get(0)).requestCount());
        var bucket = (ApiMetrics.Bucket) rows.get(1);
        assertEquals(2, bucket.peakTps());
        assertEquals(3, bucket.serverErrorCount());
        assertEquals(0.3, bucket.avgTps());
    }

    private String token(String role) {
        return "Bearer " + jwt.issue("987654", role);
    }

    @Test
    void adminCanDiscoverRegisteredRoutesAndLiveTraffic() throws Exception {
        for (String path : List.of("alert-options", "metrics/live")) {
            mvc.perform(get(BASE + path)).andExpect(status().isUnauthorized());
            mvc.perform(get(BASE + path).header("Authorization", token("CUSTOMER"))).andExpect(status().isForbidden());
        }
        mvc.perform(get(BASE + "alert-options").header("Authorization", token("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.routes[*].route").value(org.hamcrest.Matchers.hasItem("/api/v1/shops")))
                .andExpect(jsonPath("$.data.channels").value(org.hamcrest.Matchers.hasItem("LOG")));
        assertFalse(metrics.registered("GET", BASE + "metrics/live"));
        var key = new ApiMetrics.Route("GET", "/api/v1/shops");
        metrics.record(key, clock.instant().getEpochSecond() - 2, 503);
        mvc.perform(get(BASE + "metrics/live").header("Authorization", token("ADMIN")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.tps.length()").value(60))
                .andExpect(jsonPath("$.data.serverErrors").value(org.hamcrest.Matchers.greaterThan(0)));
    }

    @Test
    void accessAndTemplateAggregation() throws Exception {
        String url = BASE + "metrics";
        mvc.perform(get(url)).andExpect(status().isUnauthorized());
        mvc.perform(get(url).header("Authorization", token("CUSTOMER"))).andExpect(status().isForbidden());
        String admin = token("ADMIN");
        mvc.perform(get(url).header("Authorization", admin).param("bucketSeconds", "2")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/shops/not-a-number")).andExpect(status().isBadRequest());
        mvc.perform(get(url).header("Authorization", admin).param("route", "/api/v1/shops/{shopId}")
                .param("method", "GET").param("bucketSeconds", "300"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.items[0].clientErrorCount").value(
                        org.hamcrest.Matchers.greaterThanOrEqualTo(1)));
    }

    @Test
    void rulesReplayVersionAndCooldown() throws Exception {
        String admin = token("ADMIN");
        String url = BASE + "alert-rules";
        mvc.perform(post(url).header("Authorization", admin).contentType("application/json").content(RULE))
                .andExpect(status().isBadRequest());
        mvc.perform(post(url).header("Authorization", admin).header("Idempotency-Key", "email")
                .contentType("application/json").content(RULE.replace("LOG","EMAIL"))).andExpect(status().isBadRequest());
        var request = post(url).header("Authorization", admin).header("Idempotency-Key", "abc")
                .contentType("application/json").content(RULE);
        String body = mvc.perform(request).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String id = mapper.readTree(body).path("data").path("ruleId").asText();
        mvc.perform(request).andExpect(status().isCreated()).andExpect(jsonPath("$.data.ruleId").value(id));
        mvc.perform(post(url).header("Authorization", admin).header("Idempotency-Key", "other")
                .contentType("application/json").content(RULE)).andExpect(status().isConflict());
        long start = clock.instant().getEpochSecond() + 30;
        var key = new ApiMetrics.Route("GET", "/api/v1/shops");
        for (int offset : new int[]{0,1,1,2,2,6,6}) metrics.record(key, start + offset, 200);
        alerts.evaluate(start, start + 7);
        alerts.evaluate(start, start + 7);
        alerts.deliver(start + 8);
        mvc.perform(get(BASE + "alert-events").header("Authorization", admin).param("ruleId", id)
                .param("to", Instant.ofEpochSecond(start + 9).toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(2))
                .andExpect(jsonPath("$.data.items[0].deliveries[0].status").value("SENT"))
                .andExpect(jsonPath("$.data.items[1].observedValue").value(2));
        var edit = patch(url + "/" + id).header("Authorization", admin).contentType("application/json")
                .content(RULE.replace("true", "false,\"expectedVersion\":1"));
        mvc.perform(edit).andExpect(status().isOk()).andExpect(jsonPath("$.data.version").value(2));
        mvc.perform(edit).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("VERSION_CONFLICT"));
        var logs = db.queryForList("select * from admin_rule_audit where rule_type='API_ALERT' and rule_id=? order by audit_id", id);
        assertEquals(2, logs.size());
        assertNull(logs.get(0).get("before_json"));
        assertEquals(987654L, logs.get(1).get("admin_id"));
        assertEquals(logs.get(0).get("after_json"), logs.get(1).get("before_json"));
        assertFalse(mapper.readTree((String) logs.get(1).get("after_json")).get("enabled").asBoolean());
    }

    @Test
    void loopbackServerProtectsData() throws Exception {
        MonitorHttpServer server = new MonitorHttpServer(metrics, jwt, accounts, clock, 0);
        server.start();
        try {
            metrics.record(new ApiMetrics.Route("GET", "/api/v1/shops"), clock.instant().getEpochSecond() - 2, 200);
            var client = HttpClient.newHttpClient();
            var req = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + server.port() + "/apistat"));
            var html = HttpResponse.BodyHandlers.ofString();
            assertFalse(client.send(req.GET().build(), html).body().contains("/api/v1/shops"));
            assertEquals(403, client.send(req.setHeader("Authorization", token("CUSTOMER")).build(), html).statusCode());
            assertTrue(client.send(req.setHeader("Authorization", token("ADMIN")).build(), html).body().contains("/api/v1/shops"));
            assertEquals(405, client.send(req.POST(HttpRequest.BodyPublishers.noBody()).build(), html).statusCode());
        } finally {
            server.stop();
        }
    }
}

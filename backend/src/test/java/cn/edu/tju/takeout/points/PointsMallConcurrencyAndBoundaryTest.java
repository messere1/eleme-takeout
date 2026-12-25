package cn.edu.tju.takeout.points;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import cn.edu.tju.takeout.auth.JwtService;
import cn.edu.tju.takeout.common.BusinessException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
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
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:points_comprehensive;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE"
})
@AutoConfigureMockMvc
class PointsMallConcurrencyAndBoundaryTest {
    private static final AtomicLong IDS = new AtomicLong(960000);

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate db;
    @Autowired JwtService jwt;
    @Autowired Clock clock;
    @Autowired PointService pointService;
    @Autowired PointRuleService pointRuleService;
    @Autowired PointRewardService pointRewardService;
    @Autowired PointRewardTask pointRewardTask;
    @Autowired PointRefundService pointRefundService;
    @Autowired PointExpiryTask pointExpiryTask;

    private long userId;
    private long otherUserId;
    private long merchantId;
    private long otherMerchantId;
    private long productId;

    @BeforeEach
    void setUp() {
        userId = IDS.incrementAndGet();
        otherUserId = IDS.incrementAndGet();
        merchantId = IDS.incrementAndGet();
        otherMerchantId = IDS.incrementAndGet();
        productId = IDS.incrementAndGet();

        seedUser(userId);
        seedUser(otherUserId);
        seedMerchantWithShop(merchantId, productId, 10, 500L);
        seedMerchantWithShop(otherMerchantId, IDS.incrementAndGet(), 5, 500L);
    }

    private void seedUser(long uid) {
        db.update("INSERT INTO users(id,username,phone,password_hash,nickname,created_at) VALUES(?,?,?,'test','u',CURRENT_TIMESTAMP)",
                uid, "pm_u_" + uid, "13920" + uid);
        db.update("INSERT INTO wallets(id,owner_type,owner_id,principal) VALUES(?,'CUSTOMER',?,10000)", "C" + uid, uid);
    }

    private void seedMerchantWithShop(long mid, long pid, int stock, long pointsPrice) {
        db.update("INSERT INTO merchants(id,merchant_name,phone,password_hash,business_scope,created_at) VALUES(?,?,?,'test','food',CURRENT_TIMESTAMP)",
                mid, "pm_m_" + mid, "13820" + mid);
        db.update("INSERT INTO shops(id,merchant_id,shop_name,status,redemption_fee) VALUES(?,?,'shop','OPEN',0)", mid, mid);
        db.update("INSERT INTO categories(id,shop_id,name,sort_order) VALUES(?,?,'cat',1)", mid, mid);
        db.update("""
                INSERT INTO products(id,shop_id,category_id,name,price,stock,status,points_enabled,points_price,points_version)
                VALUES(?,?,?,'mall-item',20.00,?,'ON_SALE',TRUE,?,1)
                """, pid, mid, mid, stock, pointsPrice);
    }

    private String token(long uid, String role) {
        return "Bearer " + jwt.issue(Long.toString(uid), role);
    }

    private MvcResult send(MockHttpServletRequestBuilder req, long uid, String role, String idemKey, Object body) throws Exception {
        req.header("Authorization", token(uid, role));
        if (idemKey != null) req.header("Idempotency-Key", idemKey);
        if (body != null) req.contentType("application/json").content(json.writeValueAsBytes(body));
        return mvc.perform(req).andReturn();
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

    // ==================== CONCURRENCY TESTS ====================

    @Test
    void concurrentFifoPointSpendsNeverOverdrawOrGoNegative() throws Exception {
        // Seed 2 lots totaling 300 points (150 + 150)
        Instant now = clock.instant();
        pointService.grant(userId, "lotA:" + userId, PointRule.Channel.ORDER_COMPLETED, now.minus(10, ChronoUnit.DAYS), BigDecimal.valueOf(150));
        pointService.grant(userId, "lotB:" + userId, PointRule.Channel.ORDER_COMPLETED, now, BigDecimal.valueOf(150));
        var quote = pointService.previewDiscount(userId, BigDecimal.valueOf(100), 100);

        List<Boolean> results = runConcurrently(6, idx -> {
            try {
                pointService.spend(userId, "conc-pay:" + userId + ":" + idx, BigDecimal.valueOf(100), quote);
                return true;
            } catch (BusinessException ex) {
                assertThat(ex.code()).isEqualTo("INSUFFICIENT_POINTS");
                return false;
            }
        });

        assertThat(results.stream().filter(Boolean::booleanValue).count()).isEqualTo(3);
        assertThat(pointService.summary(userId).availablePoints()).isZero();
        Long negativeLots = db.queryForObject("SELECT COUNT(*) FROM point_lots WHERE user_id=? AND remaining_points<0",
                Long.class, userId);
        assertThat(negativeLots).isZero();
    }

    @Test
    void concurrentMallRedemptionsWithFreshMerchantWalletNeverOversellOrThrow500() throws Exception {
        // Note: merchantId intentionally has NO pre-created wallet row (tests concurrent WalletService.open + stock!)
        long limitedPid = IDS.incrementAndGet();
        db.update("""
                INSERT INTO products(id,shop_id,category_id,name,price,stock,status,points_enabled,points_price,points_version)
                VALUES(?,?,?,'limited-gift',10.00,2,'ON_SALE',TRUE,500,1)
                """, limitedPid, merchantId, merchantId);

        List<Long> buyers = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            long u = IDS.incrementAndGet();
            seedUser(u);
            pointService.grant(u, "seed-mall:" + u, PointRule.Channel.ORDER_COMPLETED, clock.instant(), BigDecimal.valueOf(1000));
            buyers.add(u);
        }

        List<Integer> statuses = runConcurrently(6, idx -> {
            long u = buyers.get(idx);
            try {
                return send(post("/api/v2/points/mall/redemptions"), u, "CUSTOMER", "mall-race-" + u, Map.of(
                        "itemId", limitedPid,
                        "quantity", 1,
                        "pointsPrice", 500,
                        "recipientName", "张三",
                        "recipientPhone", "13800138001",
                        "deliveryAddress", "天津大学北洋园校区"
                )).getResponse().getStatus();
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });

        assertThat(statuses.stream().filter(s -> s == 201).count()).isEqualTo(2);
        assertThat(statuses.stream().filter(s -> s == 404 || s == 409).count()).isEqualTo(4);
        assertThat(statuses).doesNotContain(500);
        Integer remainingStock = db.queryForObject("SELECT stock FROM products WHERE id=?", Integer.class, limitedPid);
        assertThat(remainingStock).isZero();
        Long merchantFrozen = db.queryForObject("SELECT frozen FROM wallets WHERE owner_type='MERCHANT' AND owner_id=?",
                Long.class, merchantId);
        assertThat(merchantFrozen).isEqualTo(1000L);
    }

    @Test
    void concurrentPointRuleCreateWithSameKeyAndUnseededAdminNeverThrows500() throws Exception {
        long syntheticAdmin = IDS.incrementAndGet();
        Instant from = clock.instant().plus(30, ChronoUnit.DAYS);
        Instant to = from.plus(10, ChronoUnit.DAYS);
        String key = "rule-race-" + syntheticAdmin;
        var req = new PointRule.Request(PointRule.Kind.EARN, PointRule.Channel.CAMPAIGN_COMPLETED, false,
                from, to, 1, new PointRule.Config(10, 0, 30, null));

        List<Long> ruleIds = runConcurrently(6, idx -> pointRuleService.create(syntheticAdmin, key, req).ruleId());
        assertThat(ruleIds).hasSize(6);
        assertThat(ruleIds.stream().distinct().count()).isEqualTo(1);
    }

    @Test
    void concurrentPointRuleToggleEnforcesOptimisticLocking() throws Exception {
        Instant from = clock.instant().plus(40, ChronoUnit.DAYS);
        var created = pointRuleService.create(1L, "toggle-race-" + userId,
                new PointRule.Request(PointRule.Kind.EARN, PointRule.Channel.CAMPAIGN_COMPLETED, false,
                        from, from.plus(5, ChronoUnit.DAYS), 1, new PointRule.Config(5, 0, 30, null)));

        List<String> outcomes = runConcurrently(4, idx -> {
            try {
                pointRuleService.toggle(1L, created.ruleId(), new PointRule.Toggle(true, 1));
                return "OK";
            } catch (BusinessException ex) {
                return ex.code();
            }
        });

        assertThat(outcomes.stream().filter("OK"::equals).count()).isEqualTo(1);
        assertThat(outcomes.stream().filter("VERSION_CONFLICT"::equals).count()).isEqualTo(3);
    }

    @Test
    void concurrentRewardDispatchAndRefundAdjustStayConsistent() throws Exception {
        long orderId = IDS.incrementAndGet();
        pointRewardService.append(userId, orderId, BigDecimal.valueOf(100), clock.instant());

        // 4 threads concurrently processing same due order -> strictly 1 EARN entry (100 pts)
        runConcurrently(4, idx -> {
            pointRewardService.process(orderId);
            return true;
        });
        assertThat(pointService.summary(userId).availablePoints()).isEqualTo(100);

        // Concurrent partial refunds exceeding paid amount -> strictly 1 wins, rest get 409
        List<String> refOutcomes = runConcurrently(4, idx -> {
            try {
                pointRefundService.adjustForRefund(new PointRefundService.RefundContext(
                        userId, orderId, IDS.incrementAndGet(), BigDecimal.valueOf(100), BigDecimal.valueOf(60)));
                return "OK";
            } catch (BusinessException ex) {
                return ex.code();
            }
        });
        assertThat(refOutcomes.stream().filter("OK"::equals).count()).isEqualTo(1);
        assertThat(refOutcomes.stream().filter(c -> !"OK".equals(c)).count()).isEqualTo(3);
    }

    @Test
    void concurrentExpiryAndSpendNeverProduceInconsistentBalance() throws Exception {
        Instant now = clock.instant();
        pointService.grant(userId, "exp-old:" + userId, PointRule.Channel.ORDER_COMPLETED, now.minus(10, ChronoUnit.DAYS), BigDecimal.valueOf(100));
        pointService.grant(userId, "exp-new:" + userId, PointRule.Channel.ORDER_COMPLETED, now, BigDecimal.valueOf(100));
        // Expire first lot in DB
        db.update("UPDATE point_lots SET expires_at=? WHERE user_id=? AND expires_at < ?",
                java.sql.Timestamp.from(now.minusSeconds(60)), userId, java.sql.Timestamp.from(now.plus(360, ChronoUnit.DAYS)));
        var quote = pointService.previewDiscount(userId, BigDecimal.valueOf(100), 100);

        List<String> results = runConcurrently(2, idx -> {
            if (idx == 0) {
                pointExpiryTask.expire();
                return "EXPIRED";
            } else {
                pointService.spend(userId, "exp-spend:" + userId, BigDecimal.valueOf(100), quote);
                return "SPENT";
            }
        });
        assertThat(results).containsExactlyInAnyOrder("EXPIRED", "SPENT");
        assertThat(pointService.summary(userId).availablePoints()).isZero();
    }

    // ==================== BOUNDARY, MATH & REGRESSION TESTS ====================

    @Test
    void pointRuleBoundariesAndNanosecondIdempotencyAndOverflowGuards() {
        // Nanosecond Instant retry must replay cleanly instead of 409 IDEMPOTENCY_CONFLICT
        Instant fromNanos = Instant.parse("2030-01-01T00:00:00.123456789Z");
        Instant toNanos = Instant.parse("2030-02-01T00:00:00.987654321Z");
        var nanoReq = new PointRule.Request(PointRule.Kind.EARN, PointRule.Channel.CAMPAIGN_COMPLETED, false,
                fromNanos, toNanos, 1, new PointRule.Config(5, 0, 30, null));
        String key = "nano-" + userId;
        var first = pointRuleService.create(1L, key, nanoReq);
        assertThat(pointRuleService.create(1L, key, nanoReq)).isEqualTo(first);

        // maxDiscountBps = 0 must be rejected (400)
        var zeroBpsReq = new PointRule.Request(PointRule.Kind.REDEEM, PointRule.Channel.ORDER_CHECKOUT, true,
                fromNanos, toNanos, 1, new PointRule.Config(null, 100, null, 0));
        assertThatThrownBy(() -> pointRuleService.create(1L, "zero-bps-" + userId, zeroBpsReq))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).status().value()).isEqualTo(400);

        // Non-100 pointsPerYuan must reject fractional-point waste (e.g. 3 pts @ 200 pts/yuan -> 0.01 wastes 1 pt)
        var rule200 = new PointRule(999L, 1, PointRule.Kind.REDEEM, PointRule.Channel.ORDER_CHECKOUT, true,
                fromNanos, toNanos, 1, new PointRule.Config(null, 200, null, 5000));
        assertThat(rule200.discount(BigDecimal.TEN, 2)).isEqualByComparingTo("0.01");
        assertThatThrownBy(() -> rule200.discount(BigDecimal.TEN, 3))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).status().value()).isEqualTo(400);

        // Reward overflow must throw 400 validation error instead of 500 ArithmeticException
        var hugeRule = new PointRule(998L, 1, PointRule.Kind.EARN, PointRule.Channel.ORDER_COMPLETED, true,
                fromNanos, toNanos, 1, new PointRule.Config(Integer.MAX_VALUE, Integer.MAX_VALUE, 30, null));
        assertThatThrownBy(() -> hugeRule.reward(new BigDecimal("99999999999999.00")))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).status().value()).isEqualTo(400);

        // Minimum ¥0.01 payable boundary: amount = 0.01 cannot use any positive points
        assertThatThrownBy(() -> rule200.discount(new BigDecimal("0.01"), 2))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void redeemProductIsIdempotentAndDisablingRedeemRuleReturnsQuoteExpired() {
        pointService.grant(userId, "seed-q:" + userId, PointRule.Channel.ORDER_COMPLETED, clock.instant(), BigDecimal.valueOf(500));
        long orderId = IDS.incrementAndGet();
        long entry1 = pointService.redeemProduct(userId, orderId, 100);
        assertThat(pointService.redeemProduct(userId, orderId, 100)).isEqualTo(entry1);
        assertThatThrownBy(() -> pointService.redeemProduct(userId, orderId, 200))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).status().value()).isEqualTo(409);
        assertThatThrownBy(() -> pointService.redeemProduct(userId, 0, 100))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).status().value()).isEqualTo(400);

        // Quote while REDEEM rule is active, then disable REDEEM rule -> spend() must return 409 QUOTE_EXPIRED
        var quote = pointService.previewDiscount(userId, BigDecimal.TEN, 100);
        db.update("UPDATE point_rules SET enabled=FALSE WHERE kind='REDEEM'");
        try {
            assertThatThrownBy(() -> pointService.spend(userId, "stale-q:" + userId, BigDecimal.TEN, quote))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).code()).isEqualTo("QUOTE_EXPIRED");
        } finally {
            db.update("UPDATE point_rules SET enabled=TRUE WHERE kind='REDEEM'");
        }
    }

    @Test
    void mallControllerEdgeCasesClosedWalletMissingShopAndRbac() throws Exception {
        // Merchant with no shop calling delivery fee API -> 404 (not 500)
        long noShopMerchant = IDS.incrementAndGet();
        db.update("INSERT INTO merchants(id,merchant_name,phone,password_hash,business_scope,created_at) VALUES(?,?,?,'test','food',CURRENT_TIMESTAMP)",
                noShopMerchant, "noshop_" + noShopMerchant, "13890" + noShopMerchant);
        mvc.perform(get("/api/v2/merchant/points/delivery").header("Authorization", token(noShopMerchant, "MERCHANT")))
                .andExpect(status().isNotFound());
        assertThat(send(patch("/api/v2/merchant/points/delivery"), noShopMerchant, "MERCHANT", null,
                Map.of("deliveryFeeCents", 300)).getResponse().getStatus()).isEqualTo(404);

        // Explicit null on optional newPriceCents allowed, non-boolean proportional rejected 400
        assertThat(send(patch("/api/v2/merchant/points/products/" + productId), merchantId, "MERCHANT", null,
                Map.of("enabled", true, "pointsPrice", 400, "expectedVersion", 1, "proportional", "true"))
                .getResponse().getStatus()).isEqualTo(400);
        String nullPricePayload = "{\"enabled\":true,\"pointsPrice\":400,\"expectedVersion\":1,\"newPriceCents\":null}";
        mvc.perform(patch("/api/v2/merchant/points/products/" + productId)
                        .header("Authorization", token(merchantId, "MERCHANT"))
                        .contentType("application/json").content(nullPricePayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.pointsPrice").value(400));

        // Explicit null on deliveryFeeCents in redeem + closed customer wallet -> 409 (not 404 or 400)
        pointService.grant(userId, "closed-w:" + userId, PointRule.Channel.ORDER_COMPLETED, clock.instant(), BigDecimal.valueOf(1000));
        db.update("UPDATE wallets SET status='CLOSED' WHERE owner_type='CUSTOMER' AND owner_id=?", userId);
        String redeemPayload = String.format(
                "{\"itemId\":%d,\"quantity\":1,\"pointsPrice\":400,\"deliveryFeeCents\":null,"
                        + "\"recipientName\":\"张三\",\"recipientPhone\":\"13800138001\",\"deliveryAddress\":\"天津大学\"}",
                productId);
        mvc.perform(post("/api/v2/points/mall/redemptions")
                        .header("Authorization", token(userId, "CUSTOMER"))
                        .header("Idempotency-Key", "closed-w-" + userId)
                        .contentType("application/json").content(redeemPayload))
                .andExpect(status().isConflict());

        // RBAC & cross-tenant IDOR checks
        mvc.perform(get("/api/v2/admin/point-rules").header("Authorization", token(userId, "CUSTOMER")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v2/admin/point-rules").header("Authorization", token(merchantId, "MERCHANT")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v2/admin/points/settlements").header("Authorization", token(merchantId, "MERCHANT")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v2/merchant/points/products/" + productId).header("Authorization", token(otherMerchantId, "MERCHANT")))
                .andExpect(status().isNotFound());
    }
}

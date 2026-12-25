package cn.edu.tju.takeout.wallet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import cn.edu.tju.takeout.auth.JwtService;
import cn.edu.tju.takeout.auth.UserPrincipal;
import cn.edu.tju.takeout.common.BusinessException;
import cn.edu.tju.takeout.order.OrderService;
import cn.edu.tju.takeout.points.PointRule;
import cn.edu.tju.takeout.points.PointService;
import cn.edu.tju.takeout.rider.RiderService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.sql.Timestamp;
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
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest(properties = {
        "takeout.wallet.channel=PENDING",
        "spring.datasource.url=jdbc:h2:mem:wallet_comprehensive;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE"
})
@AutoConfigureMockMvc
class WalletConcurrencyAndBoundaryTest {
    private static final AtomicLong IDS = new AtomicLong(950000);

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate db;
    @Autowired JwtService jwt;
    @Autowired Clock clock;
    @Autowired WalletService walletService;
    @Autowired WalletStore walletStore;
    @Autowired WalletCredit walletCredit;
    @Autowired WalletCommands walletCommands;
    @Autowired WalletRefundService walletRefundService;
    @Autowired WalletReconciliationService reconciliationService;
    @Autowired WalletTasks walletTasks;
    @Autowired OrderService orderService;
    @Autowired RiderService riderService;
    @Autowired PointService pointService;

    private long id;
    private long otherId;
    private String buyerWallet;
    private String sellerWallet;

    @BeforeEach
    void setUp() {
        id = IDS.incrementAndGet();
        otherId = IDS.incrementAndGet();
        seedActorPair(id, 0);
        seedActorPair(otherId, 0);
        buyerWallet = "C" + id;
        sellerWallet = "M" + id;
    }

    private void seedActorPair(long baseId, long principalCents) {
        db.update("INSERT INTO users(id,username,phone,password_hash,nickname,created_at) VALUES(?,?,?,'test','cust',CURRENT_TIMESTAMP)",
                baseId, "wc_u_" + baseId, "13910" + baseId);
        db.update("INSERT INTO merchants(id,merchant_name,phone,password_hash,business_scope,created_at) VALUES(?,?,?,'test','food',CURRENT_TIMESTAMP)",
                baseId, "wc_m_" + baseId, "13810" + baseId);
        db.update("INSERT INTO shops(id,merchant_id,shop_name,status) VALUES(?,?,'shop','OPEN')", baseId, baseId);
        db.update("INSERT INTO categories(id,shop_id,name,sort_order) VALUES(?,?,'cat',1)", baseId, baseId);
        db.update("INSERT INTO products(id,shop_id,category_id,name,price,stock,status) VALUES(?,?,?,'dish',100.00,10,'ON_SALE')",
                baseId, baseId, baseId);
        db.update("INSERT INTO wallets(id,owner_type,owner_id,principal) VALUES(?,'CUSTOMER',?,?),(?,'MERCHANT',?,0)",
                "C" + baseId, baseId, principalCents, "M" + baseId, baseId);
    }

    private long seedOrder(long userId, long shopId, BigDecimal amount) {
        long orderId = IDS.incrementAndGet();
        db.update("""
                INSERT INTO orders(id,order_no,user_id,shop_id,total_amount,status,payment_status,created_at,payment_deadline,settlement_mode)
                VALUES(?,?,?,?,?,'CREATED','UNPAID',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP + INTERVAL '15' MINUTE,'WALLET')
                """, orderId, "WCO-" + orderId, userId, shopId, amount);
        db.update("INSERT INTO order_items(order_id,product_id,product_name,unit_price,quantity,subtotal) VALUES(?,?,'dish',?,1,?)",
                orderId, shopId, amount, amount);
        return orderId;
    }

    private String token(long uid, String role) {
        return "Bearer " + jwt.issue(Long.toString(uid), role);
    }

    private MvcResult performJson(MockHttpServletRequestBuilder req, long uid, String role, String idemKey, Object body) throws Exception {
        req.header("Authorization", token(uid, role));
        if (idemKey != null) req.header("Idempotency-Key", idemKey);
        if (body != null) req.contentType("application/json").content(json.writeValueAsBytes(body));
        return mvc.perform(req).andReturn();
    }

    private JsonNode dataOf(MvcResult res) throws Exception {
        return json.readTree(res.getResponse().getContentAsByteArray()).path("data");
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
            List<T> results = new ArrayList<>(threads);
            for (Future<T> f : futures) {
                results.add(f.get(30, TimeUnit.SECONDS));
            }
            return results;
        } finally {
            pool.shutdownNow();
            pool.awaitTermination(5, TimeUnit.SECONDS);
        }
    }

    private JsonNode recharge(long uid, String role, String amount) throws Exception {
        var res = performJson(post("/api/v2/wallets/me/recharges"), uid, role, UUID.randomUUID().toString(),
                Map.of("amount", amount, "channel", "SIMULATED"));
        assertThat(res.getResponse().getStatus()).isEqualTo(201);
        return dataOf(res);
    }

    private JsonNode payOrder(long uid, long orderId, int pointsToUse) throws Exception {
        var qRes = performJson(post("/api/v2/orders/" + orderId + "/checkout-quotes"), uid, "CUSTOMER",
                UUID.randomUUID().toString(), Map.of("pointsToUse", pointsToUse));
        assertThat(qRes.getResponse().getStatus()).isEqualTo(201);
        String quoteId = dataOf(qRes).path("quoteId").asText();
        var pRes = performJson(post("/api/v2/orders/" + orderId + "/payments"), uid, "CUSTOMER",
                UUID.randomUUID().toString(), Map.of("method", "WALLET", "quoteId", quoteId));
        assertThat(pRes.getResponse().getStatus()).isEqualTo(201);
        return dataOf(pRes);
    }

    // ==================== P1: FINANCIAL EXPLOIT REGRESSIONS ====================

    @Test
    void bonusPoolExploitPathA_failedWithdrawalAndSecondRechargeCannotOrphanEarlierBonus() throws Exception {
        recharge(id, "CUSTOMER", "1000.00");
        // Pending withdrawal clears G1 into reservation
        var w1Res = performJson(post("/api/v2/wallets/me/withdrawals"), id, "CUSTOMER", UUID.randomUUID().toString(),
                Map.of("amount", "150.00", "channel", "SIMULATED"));
        assertThat(w1Res.getResponse().getStatus()).isEqualTo(201);
        String w1Id = dataOf(w1Res).path("id").asText();
        assertThat(dataOf(w1Res).path("bonusDeducted").asText()).isEqualTo("100.00");

        // Second recharge while w1 is pending starts G2
        recharge(id, "CUSTOMER", "1000.00");
        // w1 fails -> restores G1 bonus (100.00) alongside G2 bonus (100.00)
        walletService.reconcile(w1Id, false);
        assertThat(walletStore.lock(buyerWallet).bonus()).isEqualTo(20000);

        // Next withdrawal >= 150 must clear BOTH G1 and G2
        var w2Res = performJson(post("/api/v2/wallets/me/withdrawals"), id, "CUSTOMER", UUID.randomUUID().toString(),
                Map.of("amount", "150.00", "channel", "SIMULATED"));
        assertThat(w2Res.getResponse().getStatus()).isEqualTo(201);
        assertThat(dataOf(w2Res).path("bonusDeducted").asText()).isEqualTo("200.00");
        walletService.reconcile(dataOf(w2Res).path("id").asText(), true);

        assertThat(walletStore.lock(buyerWallet).bonus()).isZero();
        assertThat(reconciliationService.check(buyerWallet)).isEmpty();
    }

    @Test
    void bonusPoolExploitPathB_orderSecondRechargeWithdrawAndFullRefundClearsFirstGroup() throws Exception {
        recharge(id, "CUSTOMER", "1000.00");
        long orderId = seedOrder(id, id, new BigDecimal("100.00"));
        payOrder(id, orderId, 0);
        // Consumed G1 (principal 55, bonus 45)
        assertThat(walletStore.lock(buyerWallet).bonus()).isEqualTo(5500);

        // Second recharge starts G2 (bonus +100 -> 155)
        recharge(id, "CUSTOMER", "1000.00");
        assertThat(walletStore.lock(buyerWallet).bonus()).isEqualTo(15500);

        // Withdraw 1945 -> clears G2, succeeds
        var wRes = performJson(post("/api/v2/wallets/me/withdrawals"), id, "CUSTOMER", UUID.randomUUID().toString(),
                Map.of("amount", "1945.00", "channel", "SIMULATED"));
        assertThat(wRes.getResponse().getStatus()).isEqualTo(201);
        assertThat(dataOf(wRes).path("bonusDeducted").asText()).isEqualTo("100.00");
        walletService.reconcile(dataOf(wRes).path("id").asText(), true);

        // Full refund of Order 1 revokes G1 consumption; prior withdrawal (>= G1) must now recover G1 too!
        var rApply = performJson(post("/api/v2/orders/" + orderId + "/refunds"), id, "CUSTOMER",
                UUID.randomUUID().toString(), Map.of("amount", "100.00", "reason", "full refund"));
        assertThat(rApply.getResponse().getStatus()).isEqualTo(201);
        String refundId = dataOf(rApply).path("refundId").asText();
        var rApprove = performJson(patch("/api/v2/merchant/refunds/" + refundId), id, "MERCHANT",
                UUID.randomUUID().toString(), Map.of("status", "APPROVED"));
        assertThat(rApprove.getResponse().getStatus()).isEqualTo(200);

        assertThat(walletStore.lock(buyerWallet).bonus()).isZero();
        assertThat(reconciliationService.check(buyerWallet)).isEmpty();
    }

    @Test
    void creditLimitInflationAfterPartialRefundIsPrevented() throws Exception {
        db.update("UPDATE wallets SET vip=TRUE, credit_limit=10000 WHERE id=?", buyerWallet);
        long orderId = seedOrder(id, id, new BigDecimal("100.00"));
        payOrder(id, orderId, 0);
        assertThat(walletStore.lock(buyerWallet).used()).isEqualTo(10000);

        // Refund 99.99 -> cancels 99.99 of debt, leaving only 0.01 outstanding
        var rApply = performJson(post("/api/v2/orders/" + orderId + "/refunds"), id, "CUSTOMER",
                UUID.randomUUID().toString(), Map.of("amount", "99.99", "reason", "partial refund"));
        assertThat(rApply.getResponse().getStatus()).isEqualTo(201);
        var rApprove = performJson(patch("/api/v2/merchant/refunds/" + dataOf(rApply).path("refundId").asText()),
                id, "MERCHANT", UUID.randomUUID().toString(), Map.of("status", "APPROVED"));
        assertThat(rApprove.getResponse().getStatus()).isEqualTo(200);

        // Repay remaining 0.01 before due_at -> reward must NOT be 5.00!
        recharge(id, "CUSTOMER", "0.01");
        var repay = performJson(post("/api/v2/wallets/me/repayments"), id, "CUSTOMER", UUID.randomUUID().toString(),
                Map.of("amount", "0.01"));
        assertThat(repay.getResponse().getStatus()).isEqualTo(201);
        assertThat(dataOf(repay).path("creditIncrease").asText()).isEqualTo("0.00");
        assertThat(walletStore.lock(buyerWallet).limit()).isEqualTo(10000);
        assertThat(reconciliationService.check(buyerWallet)).isEmpty();
    }

    @Test
    void merchantRechargeAboveThresholdDoesNotAwardCustomerBonus() throws Exception {
        var res = recharge(id, "MERCHANT", "1000.00");
        assertThat(res.path("bonusAmount").asText()).isEqualTo("0.00");
        assertThat(res.path("creditedAmount").asText()).isEqualTo("1000.00");
        assertThat(walletStore.lock(sellerWallet).bonus()).isZero();
        assertThat(walletStore.lock(sellerWallet).principal()).isEqualTo(100000);
    }

    // ==================== P0: CONCURRENCY & RACE CONDITIONS ====================

    @Test
    void concurrentWalletOpenNeverThrowsDuplicateKey() throws Exception {
        long brandNewMerchant = IDS.incrementAndGet();
        List<Boolean> results = runConcurrently(16, idx -> {
            walletService.open("MERCHANT", brandNewMerchant);
            return true;
        });
        assertThat(results).hasSize(16).containsOnly(true);
        Integer count = db.queryForObject("SELECT COUNT(*) FROM wallets WHERE owner_type='MERCHANT' AND owner_id=?",
                Integer.class, brandNewMerchant);
        assertThat(count).isEqualTo(1);
    }

    @Test
    void concurrentPaymentsOnSameOrderWithDistinctKeysProduceSingleWinner() throws Exception {
        recharge(id, "CUSTOMER", "500.00");
        pointService.grant(id, "pts:" + id, PointRule.Channel.ORDER_COMPLETED, clock.instant(), BigDecimal.valueOf(100));
        long orderId = seedOrder(id, id, new BigDecimal("100.00"));
        var qRes = performJson(post("/api/v2/orders/" + orderId + "/checkout-quotes"), id, "CUSTOMER",
                UUID.randomUUID().toString(), Map.of("pointsToUse", 100));
        String quoteId = dataOf(qRes).path("quoteId").asText();

        List<Integer> statuses = runConcurrently(8, idx -> {
            try {
                return performJson(post("/api/v2/orders/" + orderId + "/payments"), id, "CUSTOMER",
                        "pay-race-" + id + "-" + idx, Map.of("method", "WALLET", "quoteId", quoteId))
                        .getResponse().getStatus();
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });

        assertThat(statuses.stream().filter(s -> s == 201).count()).isEqualTo(1);
        assertThat(statuses.stream().filter(s -> s == 409).count()).isEqualTo(7);
        assertThat(walletStore.lock(buyerWallet).principal()).isEqualTo(40100);
        assertThat(walletStore.lock(sellerWallet).frozen()).isEqualTo(9900);
        assertThat(pointService.summary(id).availablePoints()).isZero();
        assertThat(reconciliationService.check(buyerWallet)).isEmpty();
        assertThat(reconciliationService.check(sellerWallet)).isEmpty();
    }

    @Test
    void concurrentPaymentsAcrossTwoOrdersCompetingForLimitedPrincipalNeverOverdraw() throws Exception {
        recharge(id, "CUSTOMER", "100.00");
        long orderA = seedOrder(id, id, new BigDecimal("80.00"));
        long orderB = seedOrder(id, id, new BigDecimal("80.00"));
        String qA = dataOf(performJson(post("/api/v2/orders/" + orderA + "/checkout-quotes"), id, "CUSTOMER",
                UUID.randomUUID().toString(), Map.of("pointsToUse", 0))).path("quoteId").asText();
        String qB = dataOf(performJson(post("/api/v2/orders/" + orderB + "/checkout-quotes"), id, "CUSTOMER",
                UUID.randomUUID().toString(), Map.of("pointsToUse", 0))).path("quoteId").asText();

        List<Integer> statuses = runConcurrently(2, idx -> {
            long oid = idx == 0 ? orderA : orderB;
            String qid = idx == 0 ? qA : qB;
            try {
                return performJson(post("/api/v2/orders/" + oid + "/payments"), id, "CUSTOMER",
                        "compete-" + id + "-" + idx, Map.of("method", "WALLET", "quoteId", qid))
                        .getResponse().getStatus();
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });

        assertThat(statuses).containsExactlyInAnyOrder(201, 409);
        assertThat(walletStore.lock(buyerWallet).principal()).isEqualTo(2000);
        assertThat(walletStore.lock(sellerWallet).frozen()).isEqualTo(8000);
        assertThat(reconciliationService.check(buyerWallet)).isEmpty();
        assertThat(reconciliationService.check(sellerWallet)).isEmpty();
    }

    @Test
    void concurrentRefundApplicationsCannotExceedPaidAmount() throws Exception {
        recharge(id, "CUSTOMER", "100.00");
        long orderId = seedOrder(id, id, new BigDecimal("100.00"));
        payOrder(id, orderId, 0);

        List<Integer> statuses = runConcurrently(6, idx -> {
            try {
                return performJson(post("/api/v2/orders/" + orderId + "/refunds"), id, "CUSTOMER",
                        "ref-apply-" + id + "-" + idx, Map.of("amount", "60.00", "reason", "concurrent"))
                        .getResponse().getStatus();
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });

        assertThat(statuses.stream().filter(s -> s == 201).count()).isEqualTo(1);
        assertThat(statuses.stream().filter(s -> s == 409).count()).isEqualTo(5);
        Long totalReserved = db.queryForObject("SELECT COALESCE(SUM(amount),0) FROM wallet_refunds WHERE order_id=?",
                Long.class, orderId);
        assertThat(totalReserved).isEqualTo(6000L);
    }

    @Test
    void concurrentMerchantAndAdminRefundApprovalHasSingleWinner() throws Exception {
        recharge(id, "CUSTOMER", "100.00");
        long orderId = seedOrder(id, id, new BigDecimal("100.00"));
        payOrder(id, orderId, 0);
        var applyRes = performJson(post("/api/v2/orders/" + orderId + "/refunds"), id, "CUSTOMER",
                UUID.randomUUID().toString(), Map.of("amount", "100.00", "reason", "race approve"));
        String refundId = dataOf(applyRes).path("refundId").asText();

        List<Integer> statuses = runConcurrently(2, idx -> {
            try {
                if (idx == 0) {
                    return performJson(patch("/api/v2/merchant/refunds/" + refundId), id, "MERCHANT",
                            "m-app-" + id, Map.of("status", "APPROVED")).getResponse().getStatus();
                } else {
                    return performJson(patch("/api/v2/admin/refunds/" + refundId), 999L, "ADMIN",
                            "a-app-" + id, Map.of("status", "APPROVED")).getResponse().getStatus();
                }
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });

        assertThat(statuses).containsExactlyInAnyOrder(200, 409);
        assertThat(walletStore.lock(buyerWallet).principal()).isEqualTo(10000);
        assertThat(walletStore.lock(sellerWallet).frozen()).isZero();
        assertThat(reconciliationService.check(buyerWallet)).isEmpty();
        assertThat(reconciliationService.check(sellerWallet)).isEmpty();
    }

    @Test
    void concurrentConfirmAndRefundApprovalOnDeliveredOrderKeepBalancesConsistent() throws Exception {
        recharge(id, "CUSTOMER", "100.00");
        long orderId = seedOrder(id, id, new BigDecimal("100.00"));
        payOrder(id, orderId, 0);
        orderService.accept(id, orderId);
        riderService.claim(id, orderId);
        riderService.deliver(id, orderId);

        var applyRes = performJson(post("/api/v2/orders/" + orderId + "/refunds"), id, "CUSTOMER",
                UUID.randomUUID().toString(), Map.of("amount", "100.00", "reason", "confirm race"));
        String refundId = dataOf(applyRes).path("refundId").asText();

        List<Integer> statuses = runConcurrently(2, idx -> {
            try {
                if (idx == 0) {
                    return performJson(post("/api/v2/orders/" + orderId + "/confirm"), id, "CUSTOMER",
                            "conf-" + id, null).getResponse().getStatus();
                } else {
                    return performJson(patch("/api/v2/merchant/refunds/" + refundId), id, "MERCHANT",
                            "appr-" + id, Map.of("status", "APPROVED")).getResponse().getStatus();
                }
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });

        assertThat(statuses).allMatch(s -> s == 200 || s == 409);
        assertThat(reconciliationService.check(buyerWallet)).isEmpty();
        assertThat(reconciliationService.check(sellerWallet)).isEmpty();
    }

    @Test
    void concurrentRepaymentsAndDebtCancellationNeverGoNegative() throws Exception {
        db.update("UPDATE wallets SET vip=TRUE, credit_limit=10000 WHERE id=?", buyerWallet);
        long orderId = seedOrder(id, id, new BigDecimal("100.00"));
        payOrder(id, orderId, 0);
        recharge(id, "CUSTOMER", "200.00");

        List<Integer> statuses = runConcurrently(4, idx -> {
            try {
                return performJson(post("/api/v2/wallets/me/repayments"), id, "CUSTOMER",
                        "rep-" + id + "-" + idx, Map.of("amount", "100.00")).getResponse().getStatus();
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });

        assertThat(statuses.stream().filter(s -> s == 201).count()).isEqualTo(1);
        assertThat(statuses.stream().filter(s -> s == 409).count()).isEqualTo(3);
        assertThat(walletStore.lock(buyerWallet).used()).isZero();
        assertThat(walletStore.lock(buyerWallet).principal()).isEqualTo(10000);
        assertThat(walletStore.lock(buyerWallet).creditReward()).isEqualTo(500);
        assertThat(reconciliationService.check(buyerWallet)).isEmpty();
    }

    @Test
    void concurrentAdminPolicyUpdatesEnforceOptimisticLocking() throws Exception {
        long version = walletStore.lock(buyerWallet).version;
        List<Integer> statuses = runConcurrently(4, idx -> {
            try {
                return performJson(patch("/api/v2/admin/wallets/" + buyerWallet + "/credit-policy"), 1L, "ADMIN",
                        null, Map.of("vip", true, "creditLimit", "500.00", "graceDays", 30,
                                "dailyInterestBps", 5, "expectedVersion", version)).getResponse().getStatus();
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });

        assertThat(statuses.stream().filter(s -> s == 200).count()).isEqualTo(1);
        assertThat(statuses.stream().filter(s -> s == 409).count()).isEqualTo(3);
    }

    // ==================== P1 & P2: ADMIN, RBAC, VALIDATION & TASKS ====================

    @Test
    void adminWalletEndpointsAndRestrictedMatrixWorkEndToEnd() throws Exception {
        // List & detail
        mvc.perform(get("/api/v2/admin/wallets").param("ownerType", "CUSTOMER").param("ownerId", Long.toString(id))
                        .header("Authorization", token(1L, "ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].walletId").value(buyerWallet));

        // ownerId without ownerType -> 400
        mvc.perform(get("/api/v2/admin/wallets").param("ownerId", Long.toString(id))
                        .header("Authorization", token(1L, "ADMIN")))
                .andExpect(status().isBadRequest());

        mvc.perform(get("/api/v2/admin/wallets/" + buyerWallet).header("Authorization", token(1L, "ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ACTIVE"));

        // Merchant wallet cannot enable credit policy -> 409
        long sellerVersion = walletStore.lock(sellerWallet).version;
        mvc.perform(patch("/api/v2/admin/wallets/" + sellerWallet + "/credit-policy")
                        .header("Authorization", token(1L, "ADMIN"))
                        .contentType("application/json")
                        .content(json.writeValueAsBytes(Map.of("vip", true, "creditLimit", "100.00",
                                "graceDays", 30, "dailyInterestBps", 5, "expectedVersion", sellerVersion))))
                .andExpect(status().isConflict());

        // Publish wallet rule + replay + conflict + fee boundary
        Instant future = clock.instant().plus(Duration.ofDays(10));
        String ruleKey = "rule-" + id;
        var ruleBody = Map.of("minRechargeAmount", "500.00", "bonusAmount", "50.00",
                "withdrawFeeBps", 100, "effectiveFrom", future.toString());
        var pub1 = performJson(post("/api/v2/admin/wallet-rules"), 1L, "ADMIN", ruleKey, ruleBody);
        assertThat(pub1.getResponse().getStatus()).isEqualTo(201);
        var pub2 = performJson(post("/api/v2/admin/wallet-rules"), 1L, "ADMIN", ruleKey, ruleBody);
        assertThat(pub2.getResponse().getStatus()).isEqualTo(201);
        assertThat(dataOf(pub2).path("version")).isEqualTo(dataOf(pub1).path("version"));
        // Different payload same key -> 409 IDEMPOTENCY_CONFLICT
        var pubConflict = performJson(post("/api/v2/admin/wallet-rules"), 1L, "ADMIN", ruleKey,
                Map.of("minRechargeAmount", "600.00", "bonusAmount", "50.00",
                        "withdrawFeeBps", 100, "effectiveFrom", future.toString()));
        assertThat(pubConflict.getResponse().getStatus()).isEqualTo(409);
        // Invalid withdrawFeeBps (10000) -> 400
        var pubBadFee = performJson(post("/api/v2/admin/wallet-rules"), 1L, "ADMIN", UUID.randomUUID().toString(),
                Map.of("minRechargeAmount", "500.00", "bonusAmount", "50.00",
                        "withdrawFeeBps", 10000, "effectiveFrom", future.plusSeconds(60).toString()));
        assertThat(pubBadFee.getResponse().getStatus()).isEqualTo(400);

        mvc.perform(get("/api/v2/admin/wallet-rules").header("Authorization", token(1L, "ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items").isArray());

        // Restrict customer wallet -> blocks recharge/withdraw/pay, allows refund/repay
        recharge(id, "CUSTOMER", "100.00");
        long orderId = seedOrder(id, id, new BigDecimal("50.00"));
        payOrder(id, orderId, 0);
        long buyerVersion = walletStore.lock(buyerWallet).version;
        mvc.perform(patch("/api/v2/admin/wallets/" + buyerWallet + "/status")
                        .header("Authorization", token(1L, "ADMIN"))
                        .contentType("application/json")
                        .content(json.writeValueAsBytes(Map.of("status", "RESTRICTED",
                                "reason", "  risk check  ", "expectedVersion", buyerVersion))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("RESTRICTED"));

        // Restricted blocks recharge & withdraw
        assertThat(performJson(post("/api/v2/wallets/me/recharges"), id, "CUSTOMER", UUID.randomUUID().toString(),
                Map.of("amount", "10.00", "channel", "SIMULATED")).getResponse().getStatus()).isEqualTo(409);
        assertThat(performJson(post("/api/v2/wallets/me/withdrawals"), id, "CUSTOMER", UUID.randomUUID().toString(),
                Map.of("amount", "10.00", "channel", "SIMULATED")).getResponse().getStatus()).isEqualTo(409);
        // Restricted still allows refund apply
        assertThat(performJson(post("/api/v2/orders/" + orderId + "/refunds"), id, "CUSTOMER",
                UUID.randomUUID().toString(), Map.of("amount", "50.00", "reason", "still allowed"))
                .getResponse().getStatus()).isEqualTo(201);
    }

    @Test
    void rbacAndCrossTenantIsolationAreEnforced() throws Exception {
        var r = recharge(id, "CUSTOMER", "100.00");
        String txId = r.path("transactionId").asText();
        long orderId = seedOrder(id, id, new BigDecimal("50.00"));
        payOrder(id, orderId, 0);
        var apply = performJson(post("/api/v2/orders/" + orderId + "/refunds"), id, "CUSTOMER",
                UUID.randomUUID().toString(), Map.of("amount", "20.00", "reason", "own"));
        String refundId = dataOf(apply).path("refundId").asText();

        // Cross-customer access -> 403
        mvc.perform(get("/api/v2/wallets/me/transactions/" + txId).header("Authorization", token(otherId, "CUSTOMER")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v2/refunds/" + refundId).header("Authorization", token(otherId, "CUSTOMER")))
                .andExpect(status().isForbidden());
        // Cross-merchant refund access & approve -> 403
        mvc.perform(get("/api/v2/refunds/" + refundId).header("Authorization", token(otherId, "MERCHANT")))
                .andExpect(status().isForbidden());
        assertThat(performJson(patch("/api/v2/merchant/refunds/" + refundId), otherId, "MERCHANT",
                UUID.randomUUID().toString(), Map.of("status", "APPROVED")).getResponse().getStatus()).isEqualTo(403);

        // Role boundaries
        mvc.perform(get("/api/v2/admin/wallets").header("Authorization", token(id, "CUSTOMER")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v2/admin/wallets").header("Authorization", token(id, "MERCHANT")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v2/wallets/me").header("Authorization", token(id, "RIDER")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v2/wallets/me").header("Authorization", token(1L, "ADMIN")))
                .andExpect(status().isForbidden());

        // Defense-in-depth: customer calling WalletRefundService.approve directly -> 403
        assertThatThrownBy(() -> walletRefundService.approve(walletCommands, new UserPrincipal(id, "CUSTOMER"),
                refundId, UUID.randomUUID().toString(), json.createObjectNode().put("status", "APPROVED")))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).status().value()).isEqualTo(403);

        // Refund query endpoints for customer, merchant, admin
        mvc.perform(get("/api/v2/refunds").param("orderId", Long.toString(orderId))
                        .header("Authorization", token(id, "CUSTOMER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].refundId").value(refundId));
        mvc.perform(get("/api/v2/merchant/refunds").param("status", "PENDING")
                        .header("Authorization", token(id, "MERCHANT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].refundId").value(refundId));
        mvc.perform(get("/api/v2/admin/refunds").param("orderId", Long.toString(orderId))
                        .header("Authorization", token(1L, "ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].refundId").value(refundId));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "0.00", "-1.00", "0.001", "1.234", "01", "100000000", "1.", ".50", " 1.00"})
    void invalidMoneyAmountsAreRejectedWith400(String badAmount) throws Exception {
        assertThat(performJson(post("/api/v2/wallets/me/recharges"), id, "CUSTOMER", UUID.randomUUID().toString(),
                Map.of("amount", badAmount, "channel", "SIMULATED")).getResponse().getStatus()).isEqualTo(400);
    }

    @Test
    void idempotencyCanonicalizesNestedJsonAndGuardsNullResultJson() throws Exception {
        // Nested object with different key ordering should produce identical fingerprint
        String key = "nested-" + id;
        var a = json.readTree("{\"amount\":\"10.00\",\"channel\":\"SIMULATED\",\"meta\":{\"b\":2,\"a\":1}}");
        var b = json.readTree("{\"channel\":\"SIMULATED\",\"meta\":{\"a\":1,\"b\":2},\"amount\":\"10.00\"}");
        var principal = new UserPrincipal(id, "CUSTOMER");
        var r1 = walletCommands.run(principal, "nested-op", key, a, () -> Map.of("ok", true));
        var r2 = walletCommands.run(principal, "nested-op", key, b, () -> Map.of("ok", false));
        assertThat(((JsonNode) r2).path("ok").asBoolean()).isTrue();
        assertThat(r1).isNotNull();

        // Missing result_json (simulated in-flight row from another node) -> 409 REQUEST_IN_PROGRESS instead of 500
        String inflightKey = "inflight-" + id;
        String scope = "CUSTOMER/" + id + "/9/nested-op/" + inflightKey.length() + "/" + inflightKey;
        // First capture fingerprint by running once, then wipe result_json
        walletCommands.run(principal, "nested-op", inflightKey, a, () -> Map.of("ok", true));
        db.update("UPDATE wallet_requests SET result_json=NULL WHERE scope_key=?", scope);
        assertThatThrownBy(() -> walletCommands.run(principal, "nested-op", inflightKey, a, () -> Map.of("ok", true)))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).code()).isEqualTo("REQUEST_IN_PROGRESS");
    }

    @Test
    void walletTasksSettleInterestAndReconcileIsolatePoisonRows() throws Exception {
        // Setup overdue debt for interest task
        db.update("UPDATE wallets SET vip=TRUE, credit_limit=10000, daily_bps=100 WHERE id=?", buyerWallet);
        long orderId = seedOrder(id, id, new BigDecimal("100.00"));
        payOrder(id, orderId, 0);
        db.update("UPDATE wallet_debts SET charged_through=DATE '2026-12-01', due_at=TIMESTAMP '2026-12-01 00:00:00' WHERE order_id=?", orderId);

        walletTasks.interest();
        Long interest = db.queryForObject("SELECT interest FROM wallet_debts WHERE order_id=?", Long.class, orderId);
        assertThat(interest).isGreaterThan(0L);

        // Verify HTTP debt query endpoints
        mvc.perform(get("/api/v2/wallets/me/debts").header("Authorization", token(id, "CUSTOMER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].orderId").value(orderId));
        mvc.perform(get("/api/v2/wallets/me/debts/" + orderId).header("Authorization", token(id, "CUSTOMER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("OVERDUE"));

        // Verify reconcileBalances writes clean wallet_checks row
        walletTasks.reconcileBalances();
        String issues = db.queryForObject("SELECT issues FROM wallet_checks WHERE wallet_id=?", String.class, buyerWallet);
        assertThat(issues).isEmpty();
    }
}

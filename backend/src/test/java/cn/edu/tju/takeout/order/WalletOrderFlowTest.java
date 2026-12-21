package cn.edu.tju.takeout.order;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import cn.edu.tju.takeout.auth.JwtService;
import cn.edu.tju.takeout.wallet.WalletService;
import cn.edu.tju.takeout.common.BusinessException;
import cn.edu.tju.takeout.points.PointRewardService;
import cn.edu.tju.takeout.points.PointRule;
import cn.edu.tju.takeout.points.PointService;
import cn.edu.tju.takeout.review.ReviewService;
import cn.edu.tju.takeout.rider.RiderService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Clock;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

// 独立库，HTTP 请求真实提交，覆盖 BEFORE_COMMIT 和幂等重放。
@SpringBootTest(properties = {"takeout.wallet.channel=PENDING", "spring.datasource.url=jdbc:h2:mem:wallet_flow;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE"})
@AutoConfigureMockMvc
class WalletOrderFlowTest {
    private static final AtomicLong IDS = new AtomicLong(930000);
    @Autowired JwtService jwt;
    @Autowired WalletService wallets;
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate db;
    @Autowired Clock clock;
    @Autowired OrderService service;
    @Autowired OrderMapper orders;
    @Autowired PointService points;
    @Autowired PointRewardService rewards;
    @Autowired ReviewService reviews;
    @Autowired RiderService riders;
    long id;
    String url;

    @BeforeEach
    void prepare() {
        id = IDS.incrementAndGet();
        url = "/api/v2/orders/" + id;
        db.update("INSERT INTO users(id,username,phone,password_hash,nickname,created_at) "
                + "VALUES(?,?,?,'test','customer',CURRENT_TIMESTAMP)", id, "u"+id, "13900"+id);
        db.update("INSERT INTO merchants(id,merchant_name,phone,password_hash,business_scope,created_at) "
                + "VALUES(?,?,?,'test','food',CURRENT_TIMESTAMP)", id, "m"+id, "13800"+id);
        db.update("INSERT INTO shops(id,merchant_id,shop_name,status) VALUES(?,?,'shop','OPEN')", id,id);
        db.update("INSERT INTO categories(id,shop_id,name,sort_order) VALUES(?,?,'food',1)", id,id);
        db.update("INSERT INTO products(id,shop_id,category_id,name,price,stock,status) VALUES(?,?,?,'food',101,4,'ON_SALE')",id,id,id);
        db.update("INSERT INTO orders(id,order_no,user_id,shop_id,total_amount,status,payment_status,created_at,"
                + "payment_deadline,settlement_mode) VALUES(?,?,?,?,101,'CREATED','UNPAID',CURRENT_TIMESTAMP,"
                + "CURRENT_TIMESTAMP + INTERVAL '15' MINUTE,'WALLET')",id,"o"+id,id,id);
        db.update("INSERT INTO order_items(order_id,product_id,product_name,unit_price,quantity,subtotal) "
                + "VALUES(?,?,'food',101,1,101)",id,id);
        db.update("INSERT INTO wallets(id,owner_type,owner_id,principal) VALUES(?,'CUSTOMER',?,10000),(?,'MERCHANT',?,0)",
                "C"+id,id,"M"+id,id);
        points.grant(id, "seed:"+id, PointRule.Channel.ORDER_COMPLETED, clock.instant(), BigDecimal.valueOf(100));
    }

    private JsonNode send(MockHttpServletRequestBuilder request, Object body, String role, String key) throws Exception {
        var response = mvc.perform(request.header("Authorization","Bearer "+jwt.issue(""+id,role))
                .header("Idempotency-Key",key).contentType("application/json").content(json.writeValueAsBytes(body)))
                .andExpect(status().is2xxSuccessful()).andReturn().getResponse();
        return json.readTree(response.getContentAsByteArray()).path("data");
    }

    private JsonNode postOrder(String action, Object body) throws Exception {
        return send(post(url + "/" + action), body, "CUSTOMER", UUID.randomUUID().toString());
    }

    private void pay() throws Exception {
        var quote = postOrder("checkout-quotes", Map.of("pointsToUse",100));
        var body = Map.of("method","WALLET","quoteId",quote.path("quoteId").asText());
        for (int i=0; i<2; i++) {
            assertThat(send(post(url+"/payments"),body,"CUSTOMER","pay").path("paidAmount").asText()).isEqualTo("100.00");
        }
        assertThat(points.summary(id).availablePoints()).isZero();
        assertThat(balance("principal","C")).isZero();
        assertThat(balance("frozen","M")).isEqualTo(10000);
    }

    private long balance(String column, String owner) {
        return Objects.requireNonNull(db.queryForObject("SELECT "+column+" FROM wallets WHERE id=?",
                Long.class, owner+id), "Missing wallet balance");
    }

    private JsonNode refund(String value) throws Exception {
        var row = postOrder("refunds", Map.of("amount",value,"reason","test"));
        var path = "/api/v2/merchant/refunds/"+row.path("refundId").asText();
        var body = Map.of("status","APPROVED");
        var first = send(patch(path),body,"MERCHANT","approve");
        assertThat(send(patch(path),body,"MERCHANT","approve")).isEqualTo(first);
        return first;
    }

    @Test
    void newMerchantReservesRefundExposureUntilWindowExpires() throws Exception {
        pay();
        service.accept(id,id);
        riders.claim(id,id);
        riders.deliver(id,id);
        postOrder("confirm",Map.of());
        var wallet=send(get("/api/v2/wallets/me"),Map.of(),"MERCHANT","summary");
        assertThat(wallet.path("refundReserve").asText()).isEqualTo("100.00");
        assertThat(wallet.path("withdrawableAmount").asText()).isEqualTo("0.00");
        mvc.perform(post("/api/v2/wallets/me/withdrawals").header("Authorization","Bearer "+jwt.issue(""+id,"MERCHANT"))
                .header("Idempotency-Key","too-early").contentType("application/json")
                .content(json.writeValueAsBytes(Map.of("amount","1","channel","SIMULATED"))))
                .andExpect(status().isConflict());
        expireWindow();
        assertThat(send(get("/api/v2/wallets/me"),Map.of(),"MERCHANT","summary2")
                .path("withdrawableAmount").asText()).isEqualTo("100.00");
    }

    private void completeAndWithdraw() throws Exception {
        db.update("UPDATE merchants SET created_at=CURRENT_TIMESTAMP - INTERVAL '31' DAY WHERE id=?",id);
        pay();
        service.accept(id,id);
        riders.claim(id,id);
        riders.deliver(id,id);
        postOrder("confirm",Map.of());
        var withdrawal = send(post("/api/v2/wallets/me/withdrawals"),
                Map.of("channel","SIMULATED","amount","100"),"MERCHANT","withdraw");
        wallets.reconcile(withdrawal.path("id").asText(),true);
        assertThat(balance("principal","M")).isZero();
    }

    private void expireWindow() {
        assertThat(db.update("""
                UPDATE wallet_transactions SET created_at=?
                WHERE business_id=? AND kind='SETTLEMENT_RELEASE'
                """,java.sql.Timestamp.from(clock.instant().minusSeconds(48*3600)),Long.toString(id))).isOne();
    }

    @Test
    void merchantCannotCloseDuringWindowButCanAfterExpiry() throws Exception {
        assertThatThrownBy(() -> wallets.close("MERCHANT",id)).hasMessageContaining("订单");
        completeAndWithdraw();
        assertThatThrownBy(() -> wallets.close("MERCHANT",id)).hasMessageContaining("48小时");
        expireWindow();
        mvc.perform(post(url+"/refunds").header("Authorization","Bearer "+jwt.issue(""+id,"CUSTOMER"))
                .header("Idempotency-Key","late").contentType("application/json")
                .content(json.writeValueAsBytes(Map.of("amount","1","reason","late"))))
                .andExpect(status().isConflict());
        wallets.close("MERCHANT",id);
    }

    @Test
    void pendingRefundSurvivesDeadlineAndDebitsMerchantAfterWithdrawal() throws Exception {
        completeAndWithdraw();
        var request = postOrder("refunds",Map.of("amount","40","reason","test"));
        expireWindow();
        for (String role : java.util.List.of("CUSTOMER","MERCHANT"))
            assertThatThrownBy(() -> wallets.close(role,id)).hasMessageContaining("待审退款");
        send(patch("/api/v2/merchant/refunds/"+request.path("refundId").asText()),
                Map.of("status","APPROVED"),"MERCHANT","late-review");
        assertThat(balance("principal","M")).isEqualTo(-4000);
        var risk=send(get("/api/v2/wallets/me"),Map.of(),"MERCHANT","risk").path("merchantRisk");
        assertThat(risk.path("excess").asText()).isEqualTo("40.00");
        assertThat(risk.path("suspended").asBoolean()).isFalse();
        assertThat(orders.suspendedForDebt(id,clock.instant())).isZero();
        assertThat(orders.suspendedForDebt(id,clock.instant().plusSeconds(15*86400))).isOne();
        assertThat(send(get("/api/v2/admin/wallet-alerts"),Map.of(),"ADMIN","alerts").path("items").toString())
                .contains("M"+id);
        assertThat(balance("principal","C")).isEqualTo(4000);
        assertThatThrownBy(() -> wallets.close("MERCHANT",id)).isInstanceOf(BusinessException.class);
        send(post("/api/v2/wallets/me/recharges"),Map.of("channel","SIMULATED","amount","40"),
                "MERCHANT","cover");
        assertThat(orders.suspendedForDebt(id,clock.instant().plusSeconds(16*86400))).isZero();
        wallets.close("MERCHANT",id);
    }

    @Test
    void closingCustomerAndFilingRefundCannotBothSucceed() throws Exception {
        completeAndWithdraw();
        var barrier = new CyclicBarrier(2);
        var pool = Executors.newFixedThreadPool(2);
        try {
            var close = pool.submit(() -> {
                barrier.await(10,TimeUnit.SECONDS);
                try {
                    wallets.close("CUSTOMER",id);
                    return true;
                } catch (BusinessException e) {
                    assertThat(e.getMessage()).contains("待审退款");
                    return false;
                }
            });
            var apply = pool.submit(() -> {
                barrier.await(10,TimeUnit.SECONDS);
                return mvc.perform(post(url+"/refunds").header("Authorization","Bearer "+jwt.issue(""+id,"CUSTOMER"))
                        .header("Idempotency-Key","race").contentType("application/json")
                        .content(json.writeValueAsBytes(Map.of("amount","1","reason","race"))))
                        .andReturn().getResponse().getStatus();
            });
            boolean closed = close.get(30,TimeUnit.SECONDS);
            assertThat(apply.get(30,TimeUnit.SECONDS)).isEqualTo(closed ? 409 : 201);
            assertThat(db.queryForObject("SELECT COUNT(*) FROM wallet_refunds WHERE order_id=?",Long.class,id))
                    .isEqualTo(closed ? 0L : 1L);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void neitherPartyCanTransferDirectlyEvenToTheOrderCounterparty() throws Exception {
        for (String role : new String[]{"CUSTOMER", "MERCHANT"}) {
            String target = ("CUSTOMER".equals(role) ? "M" : "C") + id;
            mvc.perform(post("/api/v2/wallets/me/transfers")
                    .header("Authorization", "Bearer " + jwt.issue("" + id, role))
                    .header("Idempotency-Key", UUID.randomUUID().toString())
                    .contentType("application/json")
                    .content(json.writeValueAsBytes(Map.of("amount","1.00","recipientWalletId",target))))
                    .andExpect(status().isNotFound());
        }
        assertThat(balance("principal","C")).isEqualTo(10000);
        assertThat(balance("principal","M")).isZero();
    }

    @Test
    void paymentAndRefundUseOrderWalletsAndShareOneEntryPerOperation() throws Exception {
        pay();
        refund("100");
        for (String kind : new String[]{"ORDER_PAYMENT", "REFUND"}) {
            String from = ("ORDER_PAYMENT".equals(kind) ? "C" : "M") + id;
            String to = ("ORDER_PAYMENT".equals(kind) ? "M" : "C") + id;
            assertThat(db.queryForList("""
                    SELECT amount FROM wallet_transactions
                    WHERE kind=? AND sender=? AND recipient=? AND status='SUCCEEDED'
                    """, Long.class, kind, from, to)).containsExactly(10000L);
        }
        assertThat(balance("principal","C")).isEqualTo(10000);
        assertThat(balance("frozen","M")).isZero();
    }

    @Test
    void concurrentApprovalsWithDifferentKeysCanOnlySettleOnce() throws Exception {
        pay();
        var row = postOrder("refunds", Map.of("amount","100","reason","test"));
        var path = "/api/v2/merchant/refunds/" + row.path("refundId").asText();
        var barrier = new CyclicBarrier(2);
        var pool = Executors.newFixedThreadPool(2);
        try {
            java.util.concurrent.Callable<Integer> approve = () -> {
                barrier.await(10, TimeUnit.SECONDS);
                return mvc.perform(patch(path).header("Authorization","Bearer "+jwt.issue(""+id,"MERCHANT"))
                        .header("Idempotency-Key",UUID.randomUUID().toString()).contentType("application/json")
                        .content(json.writeValueAsBytes(Map.of("status","APPROVED"))))
                        .andReturn().getResponse().getStatus();
            };
            var first = pool.submit(approve);
            var second = pool.submit(approve);
            assertThat(java.util.List.of(first.get(30,TimeUnit.SECONDS),second.get(30,TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(200,409);
        } finally {
            pool.shutdownNow();
        }
        assertThat(balance("principal","C")).isEqualTo(10000);
        assertThat(points.summary(id).availablePoints()).isEqualTo(100);
        assertThat(db.queryForObject("SELECT stock FROM products WHERE id=?",Integer.class,id)).isEqualTo(5);
    }

    @Test
    void legacyDataWithStaleFulfillmentStatusCannotAdvance() throws Exception {
        pay();
        db.update("UPDATE wallet_payments SET refunded=paid WHERE order_id=?",id);
        assertThatThrownBy(() -> service.accept(id,id)).isInstanceOf(BusinessException.class);
        db.update("UPDATE orders SET status='ACCEPTED' WHERE id=?",id);
        assertThat(riders.available()).noneMatch(row -> row.id() == id);
        assertThatThrownBy(() -> riders.claim(id,id)).isInstanceOf(BusinessException.class);
        db.update("UPDATE orders SET status='DELIVERING', rider_id=? WHERE id=?",id,id);
        assertThatThrownBy(() -> riders.deliver(id,id)).isInstanceOf(BusinessException.class);
        db.update("UPDATE orders SET status='DELIVERED' WHERE id=?",id);
        assertThat(orders.transitionStatus(id,"DELIVERED","COMPLETED")).isZero();
    }

    @Test
    void pendingOrRejectedRefundDoesNotCancelOrReturnPoints() throws Exception {
        pay();
        var row = postOrder("refunds", Map.of("amount","100","reason","test"));
        assertThat(orders.findById(id).orElseThrow().getRefundStatus()).isEqualTo("NONE");
        send(patch("/api/v2/merchant/refunds/"+row.path("refundId").asText()),
                Map.of("status","REJECTED"),"MERCHANT","reject");
        assertThat(balance("frozen","M")).isEqualTo(10000);
        assertThat(points.summary(id).availablePoints()).isZero();
        assertThat(service.accept(id,id).status()).isEqualTo("ACCEPTED");
    }

    @Test
    void expiredPointsAfterQuoteRollBackBorrowingAndPayment() throws Exception {
        var quote = postOrder("checkout-quotes", Map.of("pointsToUse",100));
        db.update("UPDATE wallets SET principal=0,vip=true,credit_limit=10000 WHERE id=?", "C"+id);
        db.update("UPDATE point_lots SET expires_at=CURRENT_TIMESTAMP - INTERVAL '1' DAY WHERE user_id=?",id);
        mvc.perform(post(url+"/payments").header("Authorization","Bearer "+jwt.issue(""+id,"CUSTOMER"))
                .header("Idempotency-Key","expired").contentType("application/json")
                .content(json.writeValueAsBytes(Map.of("method","WALLET","quoteId",quote.path("quoteId").asText()))))
                .andExpect(status().isConflict());
        assertThat(db.queryForObject("SELECT COUNT(*) FROM wallet_debts WHERE order_id=?",Integer.class,id)).isZero();
        assertThat(balance("used_credit","C")).isZero();
        assertThat(balance("frozen","M")).isZero();
        assertThat(orders.findById(id).orElseThrow().getPaymentStatus()).isEqualTo("UNPAID");
    }

    @Test
    void concurrentWithdrawalsReserveOnlyOnceAndAnotherWalletCanStillWithdraw() throws Exception {
        String path = "/api/v2/wallets/me/withdrawals";
        var body = Map.of("channel","SIMULATED","amount","10.00");
        var barrier = new CyclicBarrier(2);
        var pool = Executors.newFixedThreadPool(2);
        try {
            java.util.concurrent.Callable<Integer> request = () -> {
                barrier.await(10, TimeUnit.SECONDS);
                return mvc.perform(post(path).header("Authorization","Bearer "+jwt.issue(""+id,"CUSTOMER"))
                        .header("Idempotency-Key",UUID.randomUUID().toString())
                        .contentType("application/json").content(json.writeValueAsBytes(body)))
                        .andReturn().getResponse().getStatus();
            };
            var a = pool.submit(request);
            var b = pool.submit(request);
            assertThat(java.util.List.of(a.get(30,TimeUnit.SECONDS),b.get(30,TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(201,409);
        } finally {
            pool.shutdownNow();
        }
        assertThat(balance("frozen","C")).isEqualTo(1000);
        assertThat(balance("principal","C")).isEqualTo(9000);
        String pending = db.queryForObject("SELECT id FROM wallet_withdrawals WHERE wallet_id=? AND status='PENDING'",
                String.class,"C"+id);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM wallet_transactions WHERE sender=? AND kind='WITHDRAWAL'",
                Integer.class,"C"+id)).isEqualTo(1);
        assertThat(send(get("/api/v2/wallets/me"),Map.of(),"CUSTOMER","summary")
                .path("pendingWithdrawalId").asText()).isEqualTo(pending);
        send(post("/api/v2/wallets/me/recharges"),body,"MERCHANT","fund");
        send(post(path),body,"MERCHANT","merchant-withdraw");
        wallets.reconcile(pending,true);
        assertThat(send(get("/api/v2/wallets/me"),Map.of(),"CUSTOMER","summary")
                .path("pendingWithdrawalId").isNull()).isTrue();
        send(post(path),body,"CUSTOMER","next");
    }

    private String withdrawAfterSpendingBonus(String amount, String net) throws Exception {
        db.update("UPDATE wallets SET principal=0 WHERE id=?", "C"+id);
        db.update("UPDATE orders SET total_amount=100 WHERE id=?",id);
        db.update("UPDATE order_items SET unit_price=100,subtotal=100 WHERE order_id=?",id);
        db.update("INSERT INTO wallet_rules(threshold_cents,bonus_cents,fee_bps,effective_at) "
                + "VALUES(100000,10000,0,CURRENT_TIMESTAMP)");
        try {
            send(post("/api/v2/wallets/me/recharges"),Map.of("channel","SIMULATED","amount","1000"),
                    "CUSTOMER","recharge");
            assertThat(balance("bonus","C")).isEqualTo(10000);
            var quote = postOrder("checkout-quotes",Map.of("pointsToUse",0));
            postOrder("payments",Map.of("method","WALLET","quoteId",quote.path("quoteId").asText()));
            assertThat(quote.path("bonusLimit").asText()).isEqualTo("45.00");
            assertThat(balance("principal","C")).isEqualTo(94500);
            assertThat(balance("bonus","C")).isEqualTo(5500);
            var result = send(post("/api/v2/wallets/me/withdrawals"),
                    Map.of("channel","SIMULATED","amount",amount),"CUSTOMER","withdraw");
            assertThat(result.path("netAmount").asText()).isEqualTo(net);
            return result.path("id").asText();
        } finally {
            db.update("DELETE FROM wallet_rules WHERE threshold_cents=100000 AND effective_at> TIMESTAMP '2020-01-01 00:00:00'");
        }
    }

    @Test
    void realConsumptionExemptsWithdrawalAndFullRefundRechecksEligibility() throws Exception {
        String withdrawal = withdrawAfterSpendingBonus("945","945.00");
        wallets.reconcile(withdrawal,true);
        wallets.reconcile(withdrawal,true);
        assertThat(balance("principal","C")).isZero();
        assertThat(balance("bonus","C")).isEqualTo(5500);
        refund("50");
        assertThat(balance("principal","C")).isEqualTo(2750);
        assertThat(balance("bonus","C")).isEqualTo(7750);
        refund("50");
        assertThat(balance("principal","C")).isEqualTo(5500);
        assertThat(balance("bonus","C")).isZero();
        assertThat(db.queryForObject("SELECT reward_left FROM wallet_lots WHERE wallet_id=?",Long.class,"C"+id)).isZero();
    }

    @Test
    void previouslyWithheldCashStillReturnsAsPrincipalForLegacyPayments() throws Exception {
        String withdrawal=withdrawAfterSpendingBonus("750","750.00");
        wallets.reconcile(withdrawal,true);
        // 构造旧版提现，已从赠金收回55元、从本金扣回20元。
        long lot=Objects.requireNonNull(db.queryForObject("SELECT id FROM wallet_lots WHERE wallet_id=?",
                Long.class,"C"+id), "Missing wallet lot");
        db.update("UPDATE wallet_payments SET bonus_group=NULL WHERE order_id=?",id);
        db.update("UPDATE wallet_withdrawals SET deducted=7500,net=73000 WHERE id=?",withdrawal);
        db.update("UPDATE wallet_lots SET reward_left=0 WHERE id=?",lot);
        db.update("UPDATE wallets SET bonus=0 WHERE id=?","C"+id);
        db.update("INSERT INTO wallet_reservations VALUES(?,?,75000,5500)",withdrawal,lot);
        db.update("INSERT INTO wallet_bonus_recoveries(withdrawal_id,lot_id,order_id,amount) VALUES(?,?,?,2000)",
                withdrawal,lot,id);
        refund("15.55");
        assertThat(balance("principal","C")).isEqualTo(21055);
        refund("34.45");
        assertThat(balance("bonus","C")).isEqualTo(250);
        refund("50");
        assertThat(balance("principal","C")).isEqualTo(27000);
        assertThat(balance("bonus","C")).isEqualTo(2500);
        assertThat(db.queryForObject("SELECT refunded FROM wallet_bonus_recoveries WHERE order_id=?",Long.class,id))
                .isEqualTo(2000);
    }

    @Test
    void pendingWithdrawalDefersApprovalAndFailedWithdrawalRestoresOrdinaryBonus() throws Exception {
        String withdrawal = withdrawAfterSpendingBonus("945","945.00");
        var row = postOrder("refunds", Map.of("amount","100","reason","test"));
        var path = "/api/v2/merchant/refunds/"+row.path("refundId").asText();
        var body = Map.of("status","APPROVED");
        mvc.perform(patch(path).header("Authorization","Bearer "+jwt.issue(""+id,"MERCHANT"))
                .header("Idempotency-Key","retry").contentType("application/json")
                .content(json.writeValueAsBytes(body))).andExpect(status().isConflict());
        assertThat(balance("frozen","M")).isEqualTo(10000);
        assertThat(balance("bonus","C")).isEqualTo(5500);
        wallets.reconcile(withdrawal,false);
        send(patch(path),body,"MERCHANT","retry");
        assertThat(balance("principal","C")).isEqualTo(100000);
        assertThat(balance("bonus","C")).isEqualTo(10000);
    }

    @Test
    void mixedFundingReturnsEachSourceAcrossTwoApprovals() throws Exception {
        db.update("UPDATE wallets SET principal=500,vip=true,credit_limit=5000 WHERE id=?", "C"+id);
        db.update("INSERT INTO wallet_rules(threshold_cents,bonus_cents,fee_bps,effective_at) "
                + "VALUES(1000,4500,0,CURRENT_TIMESTAMP - INTERVAL '1' SECOND)");
        send(post("/api/v2/wallets/me/recharges"),Map.of("channel","SIMULATED","amount","10"),
                "CUSTOMER","recharge");
        pay();
        assertThat(balance("used_credit","C")).isEqualTo(4000);
        refund("33.33");
        refund("66.67");
        assertThat(balance("principal","C")).isEqualTo(1500);
        assertThat(balance("bonus","C")).isEqualTo(4500);
        assertThat(balance("used_credit","C")).isZero();
        assertThat(points.summary(id).availablePoints()).isEqualTo(100);
    }

    @Test
    void linkedOrderRefundCreditsOnlyThePreviouslyRecoveredDiscount() throws Exception {
        pay();
        service.accept(id,id);
        riders.claim(id,id);
        riders.deliver(id,id);
        postOrder("confirm",Map.of());
        rewards.process(id);
        long other = id + 100000;
        db.update("INSERT INTO orders(id,order_no,user_id,shop_id,total_amount,status,payment_status,created_at,"
                + "payment_deadline,settlement_mode) VALUES(?,?,?,?,10,'CREATED','UNPAID',CURRENT_TIMESTAMP,"
                + "CURRENT_TIMESTAMP + INTERVAL '15' MINUTE,'WALLET')",other,"o"+other,id,id);
        db.update("UPDATE wallets SET principal=940 WHERE id=?", "C"+id);
        String original = url;
        url = "/api/v2/orders/" + other;
        var quote = postOrder("checkout-quotes",Map.of("pointsToUse",60));
        postOrder("payments",Map.of("method","WALLET","quoteId",quote.path("quoteId").asText()));
        url = original;
        var first = refund("100");
        assertThat(first.path("walletRefundedAmount").asText()).isEqualTo("99.40");
        assertThat(first.path("pointsRevoked").asLong()).isEqualTo(40);
        url = "/api/v2/orders/" + other;
        assertThat(refund("9.40").path("recoveryCredit").asText()).isEqualTo("0.60");
        assertThat(balance("principal","C")).isEqualTo(10940);
        assertThat(points.summary(id).availablePoints()).isEqualTo(100);
    }

    @ParameterizedTest
    @ValueSource(strings={"CREATED","ACCEPTED","DELIVERING","DELIVERED"})
    void fullRefundStopsDeliveryAndRestoresOnlyBeforeAcceptance(String stage) throws Exception {
        pay();
        if (!stage.equals("CREATED")) service.accept(id,id);
        if (stage.startsWith("DELIVER")) riders.claim(id,id);
        if (stage.equals("DELIVERED")) riders.deliver(id,id);
        refund("100");
        var order = orders.findById(id).orElseThrow();
        assertThat(order.getStatus()).isEqualTo("CANCELLED");
        assertThat(order.getRefundStatus()).isEqualTo("REFUNDED");
        assertThat(balance("frozen","M")).isZero();
        assertThat(balance("principal","C")).isEqualTo(10000);
        assertThat(points.summary(id).availablePoints()).isEqualTo(100);
        assertThat(db.queryForObject("SELECT stock FROM products WHERE id=?",Integer.class,id))
                .isEqualTo(stage.equals("CREATED") ? 5 : 4);
        assertThatThrownBy(() -> service.accept(id,id)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> riders.claim(id,id)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> riders.deliver(id,id)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> reviews.publish(id,id,5,"test")).isInstanceOf(BusinessException.class);
        mvc.perform(post(url+"/confirm").header("Authorization","Bearer "+jwt.issue(""+id,"CUSTOMER"))
                .header("Idempotency-Key","confirm")).andExpect(status().isConflict());
    }

    private JsonNode redeemProduct() throws Exception {
        String merchant = "/api/v2/merchant/points/products/" + id;
        send(patch(merchant), Map.of("pointsPrice",50,"enabled",true,"expectedVersion",0),"MERCHANT","config");
        String path = "/api/v2/points/mall/redemptions";
        var body = Map.of("itemId",id,"pointsPrice",50,"quantity",2,"recipientName","顾客",
                "recipientPhone","13900001234","deliveryAddress","测试地址");
        var order = send(post(path),body,"CUSTOMER","mall");
        assertThat(send(post(path),body,"CUSTOMER","mall")).isEqualTo(order);
        assertThat(order.path("usedPoints").asLong()).isEqualTo(100);
        assertThat(points.summary(id).availablePoints()).isZero();
        assertThat(balance("principal","C")).isEqualTo(10000);
        assertThat(db.queryForObject("SELECT frozen FROM wallets WHERE owner_type='MERCHANT' AND owner_id=?",
                Long.class, id)).isEqualTo(100L);
        mvc.perform(post(path).header("Authorization","Bearer "+jwt.issue(""+id,"CUSTOMER"))
                .header("Idempotency-Key","again").contentType("application/json").content(json.writeValueAsBytes(body)))
                .andExpect(status().isConflict());
        assertThat(db.queryForObject("select stock from products where id=?",Integer.class,id)).isEqualTo(2);
        url = "/api/v2/orders/" + order.get("orderId").asLong();
        return order;
    }

    @Test
    void mallOpensMissingMerchantWallet() throws Exception {
        db.update("DELETE FROM wallets WHERE owner_type='MERCHANT' AND owner_id=?", id);
        redeemProduct();
    }

    @Test
    void mallRefundBeforeAcceptanceReturnsStockAndPoints() throws Exception {
        redeemProduct();
        assertThat(refund("1.00").path("pointsReturned").asLong()).isEqualTo(100);
        assertThat(balance("frozen","M")).isZero();
        assertThat(balance("principal","C")).isEqualTo(10000);
        assertThat(db.queryForObject("select stock from products where id=?",Integer.class,id)).isEqualTo(4);
    }

    @Test
    void mallDeliveryAndPartialRefundNeverCashOutPoints() throws Exception {
        long order = redeemProduct().get("orderId").asLong();
        service.accept(id,order);
        riders.claim(id,order);
        riders.deliver(id,order);
        postOrder("confirm", Map.of());
        assertThat(balance("principal","M")).isEqualTo(100);
        var review = reviews.publish(id,order,5,"test");
        reviews.reward(review.id());
        assertThat(points.summary(id).availablePoints()).isZero();
        assertThat(refund("0.35").path("pointsReturned").asLong()).isEqualTo(35);
        assertThat(balance("principal","M")).isEqualTo(65);
        assertThat(refund("0.65").path("walletRefundedAmount").asText()).isEqualTo("0.00");
        assertThat(balance("principal","M")).isZero();
        assertThat(balance("principal","C")).isEqualTo(10000);
        assertThat(points.summary(id).availablePoints()).isEqualTo(100);
    }

    @Test
    void completedWalletOrderEarnsReviewPointsOnce() throws Exception {
        pay();
        service.accept(id,id);
        riders.claim(id,id);
        riders.deliver(id,id);
        postOrder("confirm",Map.of());
        rewards.process(id);
        long before = points.summary(id).availablePoints();
        var body = Map.of("rating",4,"content","送达及时，味道好");
        var review = postOrder("review",body);
        assertThat(review.path("rating").asInt()).isEqualTo(4);
        assertThat(postOrder("review",body).path("id")).isEqualTo(review.path("id"));
        reviews.reward(review.get("id").asLong());
        reviews.reward(review.get("id").asLong());
        assertThat(points.summary(id).availablePoints()).isEqualTo(before + 5);
    }

    @Test
    void partialRefundAllowsDeliveryAndLaterRefundKeepsCompletedReviewable() throws Exception {
        pay();
        refund("40");
        assertThat(orders.findPageByUserId(id,null,null,null,10,0).get(0).getRefundStatus())
                .isEqualTo("PARTIALLY_REFUNDED");
        service.accept(id,id);
        riders.claim(id,id);
        riders.deliver(id,id);
        postOrder("confirm",Map.of());
        rewards.process(id);
        assertThat(balance("principal","M")).isEqualTo(6000);
        assertThat(points.summary(id).availablePoints()).isEqualTo(100);
        assertThat(refund("60").path("pointsRevoked").asLong()).isEqualTo(60);
        assertThat(balance("principal","M")).isZero();
        assertThat(balance("principal","C")).isEqualTo(10000);
        assertThat(points.summary(id).availablePoints()).isEqualTo(100);
        assertThat(orders.findById(id).orElseThrow().getStatus()).isEqualTo("COMPLETED");
        assertThat(reviews.publish(id,id,3,"test").rating()).isEqualTo(3);
    }
}

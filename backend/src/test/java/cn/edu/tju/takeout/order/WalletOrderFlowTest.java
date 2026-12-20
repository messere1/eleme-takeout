package cn.edu.tju.takeout.order;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import cn.edu.tju.takeout.auth.JwtService;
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
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:wallet_flow;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE")
@AutoConfigureMockMvc
class WalletOrderFlowTest {
    private static final AtomicLong IDS = new AtomicLong(930000);
    @Autowired JwtService jwt;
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
        return db.queryForObject("SELECT "+column+" FROM wallets WHERE id=?", Long.class, owner+id);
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
    void mixedFundingReturnsEachSourceAcrossTwoApprovals() throws Exception {
        db.update("UPDATE wallets SET principal=4800,vip=true,credit_limit=5000 WHERE id=?", "C"+id);
        db.update("INSERT INTO wallet_rules(threshold_cents,bonus_cents,fee_bps,effective_at) "
                + "VALUES(1000,200,0,CURRENT_TIMESTAMP - INTERVAL '1' SECOND)");
        send(post("/api/v2/wallets/me/recharges"),Map.of("channel","SIMULATED","amount","10"),
                "CUSTOMER","recharge");
        pay();
        assertThat(balance("used_credit","C")).isEqualTo(4000);
        refund("33.33");
        refund("66.67");
        assertThat(balance("principal","C")).isEqualTo(5800);
        assertThat(balance("bonus","C")).isEqualTo(200);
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

package cn.edu.tju.takeout.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import cn.edu.tju.takeout.auth.JwtService;
import cn.edu.tju.takeout.common.BusinessException;
import cn.edu.tju.takeout.points.PointService;
import cn.edu.tju.takeout.product.ProductMapper;
import cn.edu.tju.takeout.review.ReviewService;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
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

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:order_review_comprehensive;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE"
})
@AutoConfigureMockMvc
class OrderAndReviewConcurrencyBoundaryTest {
    private static final AtomicLong IDS = new AtomicLong(980000);

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate db;
    @Autowired JwtService jwt;
    @Autowired OrderService orderService;
    @Autowired ProductMapper productMapper;
    @Autowired ReviewService reviewService;
    @Autowired PointService pointService;

    private long userId;
    private long otherUserId;
    private long merchantId;
    private long shopId;
    private long productA;
    private long productB;

    @BeforeEach
    void setUp() {
        userId = IDS.incrementAndGet();
        otherUserId = IDS.incrementAndGet();
        merchantId = IDS.incrementAndGet();
        shopId = merchantId;
        productA = IDS.incrementAndGet();
        productB = IDS.incrementAndGet();

        seedUser(userId, "天津大学卫津路校区");
        seedUser(otherUserId, null);
        db.update("INSERT INTO merchants(id,merchant_name,phone,password_hash,business_scope,created_at) VALUES(?,?,?,'test','food',CURRENT_TIMESTAMP)",
                merchantId, "or_m_" + merchantId, "13840" + merchantId);
        db.update("INSERT INTO shops(id,merchant_id,shop_name,status) VALUES(?,?,'or-shop','OPEN')", shopId, merchantId);
        db.update("INSERT INTO categories(id,shop_id,name,sort_order) VALUES(?,?,'cat',1)", shopId, shopId);
        db.update("INSERT INTO products(id,shop_id,category_id,name,price,stock,status) VALUES(?,?,?,'dishA',15.00,10,'ON_SALE')",
                productA, shopId, shopId);
        db.update("INSERT INTO products(id,shop_id,category_id,name,price,stock,status) VALUES(?,?,?,'dishB',20.00,10,'ON_SALE')",
                productB, shopId, shopId);
        db.update("INSERT INTO wallets(id,owner_type,owner_id,principal) VALUES(?,'MERCHANT',?,0)", "M" + merchantId, merchantId);
    }

    private void seedUser(long uid, String address) {
        db.update("INSERT INTO users(id,username,phone,password_hash,nickname,address,created_at) VALUES(?,?,?,'test','u',?,CURRENT_TIMESTAMP)",
                uid, "or_u_" + uid, "13940" + uid, address);
        db.update("INSERT INTO wallets(id,owner_type,owner_id,principal) VALUES(?,'CUSTOMER',?,10000)", "C" + uid, uid);
    }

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

    // ==================== ORDER CONCURRENCY & BOUNDARIES ====================

    @Test
    void concurrentDoubleCheckoutBySameCustomerCreatesOnlyOneOrder() throws Exception {
        db.update("INSERT INTO cart_items(user_id,product_id,quantity) VALUES(?,?,2)", userId, productA);
        CreateOrderRequest req = new CreateOrderRequest(shopId, "张三", "13800138001", "天津大学", false);

        List<Boolean> outcomes = runConcurrently(6, idx -> {
            try {
                orderService.create(userId, req);
                return true;
            } catch (BusinessException ex) {
                return false;
            }
        });

        assertThat(outcomes.stream().filter(Boolean::booleanValue).count()).isEqualTo(1);
        Integer orderCount = db.queryForObject("SELECT COUNT(*) FROM orders WHERE user_id=? AND shop_id=?",
                Integer.class, userId, shopId);
        assertThat(orderCount).isEqualTo(1);
        Integer stock = db.queryForObject("SELECT stock FROM products WHERE id=?", Integer.class, productA);
        assertThat(stock).isEqualTo(8);
    }

    @Test
    void concurrentOppositeOrderProductCheckoutsDoNotDeadlock() throws Exception {
        // User 1 inserts A then B; User 2 inserts B then A
        db.update("INSERT INTO cart_items(user_id,product_id,quantity) VALUES(?,?,1)", userId, productA);
        db.update("INSERT INTO cart_items(user_id,product_id,quantity) VALUES(?,?,1)", userId, productB);
        db.update("INSERT INTO cart_items(user_id,product_id,quantity) VALUES(?,?,1)", otherUserId, productB);
        db.update("INSERT INTO cart_items(user_id,product_id,quantity) VALUES(?,?,1)", otherUserId, productA);

        CreateOrderRequest req = new CreateOrderRequest(shopId, "李四", "13800138002", "天津大学", false);
        List<Boolean> outcomes = runConcurrently(2, idx -> {
            orderService.create(idx == 0 ? userId : otherUserId, req);
            return true;
        });

        assertThat(outcomes).containsOnly(true);
        assertThat(db.queryForObject("SELECT stock FROM products WHERE id=?", Integer.class, productA)).isEqualTo(8);
        assertThat(db.queryForObject("SELECT stock FROM products WHERE id=?", Integer.class, productB)).isEqualTo(8);
    }

    @Test
    void offSaleProductCannotDecreaseStockAndNullUserAddressThrows400NotNpe() {
        db.update("UPDATE products SET status='OFF_SALE' WHERE id=?", productA);
        assertThat(productMapper.decreaseStockIfAvailable(productA, 1)).isZero();

        // otherUserId has address = NULL -> calling create(otherUserId, null) must throw 400 validation, not NPE
        assertThatThrownBy(() -> orderService.create(otherUserId, (String) null))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).status().value()).isEqualTo(400);
    }

    @Test
    void foreignCustomerCannotProbeWalletOrderSettlementModeViaLegacyConfirmOrPay() {
        long walletOrderId = IDS.incrementAndGet();
        db.update("""
                INSERT INTO orders(id,order_no,user_id,shop_id,total_amount,status,payment_status,created_at,payment_deadline,settlement_mode)
                VALUES(?,?,?,?,30.00,'DELIVERED','PAID',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP + INTERVAL '15' MINUTE,'WALLET')
                """, walletOrderId, "PROBE-" + walletOrderId, userId, shopId);

        // Foreign customer must get 403 FORBIDDEN (NOT 409 WALLET mode leak)
        assertThatThrownBy(() -> orderService.confirmReceived(otherUserId, walletOrderId))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).status().value()).isEqualTo(403);
        assertThatThrownBy(() -> orderService.pay(otherUserId, walletOrderId))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).status().value()).isEqualTo(403);
    }

    @Test
    void concurrentLegacyPayIsIdempotentAndCancelVsExpireRestoresStockOnce() throws Exception {
        long legacyOrderId = IDS.incrementAndGet();
        db.update("""
                INSERT INTO orders(id,order_no,user_id,shop_id,total_amount,status,payment_status,created_at,payment_deadline,settlement_mode)
                VALUES(?,?,?,?,15.00,'CREATED','UNPAID',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP + INTERVAL '15' MINUTE,'LEGACY')
                """, legacyOrderId, "LPAY-" + legacyOrderId, userId, shopId);
        db.update("INSERT INTO order_items(order_id,product_id,product_name,unit_price,quantity,subtotal) VALUES(?,?,'dishA',15.00,1,15.00)",
                legacyOrderId, productA);

        List<String> payStatuses = runConcurrently(4, idx -> orderService.pay(userId, legacyOrderId).paymentStatus());
        assertThat(payStatuses).containsOnly("PAID");

        // Cancel vs cancelExpiredOrders on an expired unpaid order restores stock strictly once
        long expOrderId = IDS.incrementAndGet();
        db.update("""
                INSERT INTO orders(id,order_no,user_id,shop_id,total_amount,status,payment_status,created_at,payment_deadline,settlement_mode)
                VALUES(?,?,?,?,15.00,'CREATED','UNPAID',CURRENT_TIMESTAMP - INTERVAL '20' MINUTE,CURRENT_TIMESTAMP - INTERVAL '5' MINUTE,'LEGACY')
                """, expOrderId, "LEXP-" + expOrderId, userId, shopId);
        db.update("INSERT INTO order_items(order_id,product_id,product_name,unit_price,quantity,subtotal) VALUES(?,?,'dishA',15.00,2,30.00)",
                expOrderId, productA);

        int stockBefore = db.queryForObject("SELECT stock FROM products WHERE id=?", Integer.class, productA);
        runConcurrently(2, idx -> {
            if (idx == 0) {
                try { orderService.cancel(userId, expOrderId); } catch (BusinessException ignored) {}
            } else {
                orderService.cancelExpiredOrders();
            }
            return true;
        });
        assertThat(db.queryForObject("SELECT status FROM orders WHERE id=?", String.class, expOrderId)).isEqualTo("CANCELLED");
        assertThat(db.queryForObject("SELECT stock FROM products WHERE id=?", Integer.class, productA)).isEqualTo(stockBefore + 2);
    }

    // ==================== REVIEW CONCURRENCY & BOUNDARIES ====================

    @Test
    void reviewAverageHandlesFractionalRatingsAndConcurrentDuplicateReviewsStaySingleRow() throws Exception {
        long order1 = seedCompletedPaidOrder(userId, shopId);
        long order2 = seedCompletedPaidOrder(otherUserId, shopId);

        // Concurrent duplicate reviews with SAME payload on order1 -> all return 200 with same review id
        List<Integer> sameStatuses = runConcurrently(4, idx -> {
            try {
                return mvc.perform(post("/api/v2/orders/" + order1 + "/review")
                                .header("Authorization", token(userId, "CUSTOMER"))
                                .contentType("application/json")
                                .content(json.writeValueAsBytes(Map.of("rating", 4, "content", "味道很不错"))))
                        .andReturn().getResponse().getStatus();
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        assertThat(sameStatuses).containsOnly(200);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM order_reviews WHERE order_id=?", Integer.class, order1)).isEqualTo(1);

        // Concurrent duplicate reviews with DIFFERENT payloads on order2 -> 1 succeeds (200), others 409
        List<Integer> diffStatuses = runConcurrently(3, idx -> {
            try {
                return mvc.perform(post("/api/v2/orders/" + order2 + "/review")
                                .header("Authorization", token(otherUserId, "CUSTOMER"))
                                .contentType("application/json")
                                .content(json.writeValueAsBytes(Map.of("rating", 5, "content", "超赞-" + idx))))
                        .andReturn().getResponse().getStatus();
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        assertThat(diffStatuses.stream().filter(s -> s == 200).count()).isEqualTo(1);
        assertThat(diffStatuses.stream().filter(s -> s == 409).count()).isEqualTo(2);

        // Average of ratings 4 and 5 MUST be 4.50 (verifying H2 integer-division bug fix!)
        mvc.perform(get("/api/v2/shops/" + shopId + "/reviews"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2))
                .andExpect(jsonPath("$.data.averageRating").value(4.5));

        // Concurrent reward dispatch grants review points strictly once (5 pts)
        Long reviewId = db.queryForObject("SELECT id FROM order_reviews WHERE order_id=?", Long.class, order1);
        runConcurrently(4, idx -> {
            reviewService.reward(reviewId);
            return true;
        });
        assertThat(pointService.summary(userId).availablePoints()).isEqualTo(5);
    }

    @Test
    void reviewValidationAndAuthorizationBoundariesAreEnforced() throws Exception {
        long completedOrder = seedCompletedPaidOrder(userId, shopId);
        long unpaidOrder = IDS.incrementAndGet();
        db.update("""
                INSERT INTO orders(id,order_no,user_id,shop_id,total_amount,status,payment_status,created_at,settlement_mode)
                VALUES(?,?,?,?,20.00,'CREATED','UNPAID',CURRENT_TIMESTAMP,'WALLET')
                """, unpaidOrder, "REV-U-" + unpaidOrder, userId, shopId);

        // Invalid ratings & contents -> 400
        for (int badRating : List.of(0, 6, -1)) {
            mvc.perform(post("/api/v2/orders/" + completedOrder + "/review")
                            .header("Authorization", token(userId, "CUSTOMER"))
                            .contentType("application/json")
                            .content(json.writeValueAsBytes(Map.of("rating", badRating, "content", "ok"))))
                    .andExpect(status().isBadRequest());
        }
        mvc.perform(post("/api/v2/orders/" + completedOrder + "/review")
                        .header("Authorization", token(userId, "CUSTOMER"))
                        .contentType("application/json")
                        .content(json.writeValueAsBytes(Map.of("rating", 5, "content", "   "))))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/v2/orders/" + completedOrder + "/review")
                        .header("Authorization", token(userId, "CUSTOMER"))
                        .contentType("application/json")
                        .content(json.writeValueAsBytes(Map.of("rating", 5, "content", "a".repeat(501)))))
                .andExpect(status().isBadRequest());

        // Foreign customer -> 403; non-completed order -> 409; nonexistent shop -> 404
        mvc.perform(post("/api/v2/orders/" + completedOrder + "/review")
                        .header("Authorization", token(otherUserId, "CUSTOMER"))
                        .contentType("application/json")
                        .content(json.writeValueAsBytes(Map.of("rating", 5, "content", "foreign"))))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v2/orders/" + unpaidOrder + "/review")
                        .header("Authorization", token(userId, "CUSTOMER"))
                        .contentType("application/json")
                        .content(json.writeValueAsBytes(Map.of("rating", 5, "content", "not completed"))))
                .andExpect(status().isConflict());
        mvc.perform(get("/api/v2/shops/999999999/reviews"))
                .andExpect(status().isNotFound());
    }

    private long seedCompletedPaidOrder(long uid, long sid) {
        long oid = IDS.incrementAndGet();
        db.update("""
                INSERT INTO orders(id,order_no,user_id,shop_id,total_amount,status,payment_status,created_at,settlement_mode)
                VALUES(?,?,?,?,20.00,'COMPLETED','PAID',CURRENT_TIMESTAMP,'WALLET')
                """, oid, "REV-O-" + oid, uid, sid);
        return oid;
    }
}

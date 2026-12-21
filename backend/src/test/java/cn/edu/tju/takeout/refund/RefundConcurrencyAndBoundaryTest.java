package cn.edu.tju.takeout.refund;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import cn.edu.tju.takeout.auth.JwtService;
import cn.edu.tju.takeout.common.BusinessException;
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
        "spring.datasource.url=jdbc:h2:mem:refund_comprehensive;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE"
})
@AutoConfigureMockMvc
class RefundConcurrencyAndBoundaryTest {
    private static final AtomicLong IDS = new AtomicLong(970000);

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate db;
    @Autowired JwtService jwt;
    @Autowired RefundService refundService;

    private long userId;
    private long otherUserId;
    private long merchantId;
    private long otherMerchantId;
    private long legacyOrderId;

    @BeforeEach
    void setUp() {
        userId = IDS.incrementAndGet();
        otherUserId = IDS.incrementAndGet();
        merchantId = IDS.incrementAndGet();
        otherMerchantId = IDS.incrementAndGet();
        legacyOrderId = IDS.incrementAndGet();

        db.update("INSERT INTO users(id,username,phone,password_hash,nickname,created_at) VALUES(?,?,?,'test','u',CURRENT_TIMESTAMP)",
                userId, "rf_u_" + userId, "13930" + userId);
        db.update("INSERT INTO users(id,username,phone,password_hash,nickname,created_at) VALUES(?,?,?,'test','u2',CURRENT_TIMESTAMP)",
                otherUserId, "rf_u_" + otherUserId, "13930" + otherUserId);
        db.update("INSERT INTO merchants(id,merchant_name,phone,password_hash,business_scope,created_at) VALUES(?,?,?,'test','food',CURRENT_TIMESTAMP)",
                merchantId, "rf_m_" + merchantId, "13830" + merchantId);
        db.update("INSERT INTO merchants(id,merchant_name,phone,password_hash,business_scope,created_at) VALUES(?,?,?,'test','food',CURRENT_TIMESTAMP)",
                otherMerchantId, "rf_m_" + otherMerchantId, "13830" + otherMerchantId);
        db.update("INSERT INTO shops(id,merchant_id,shop_name,status) VALUES(?,?,'shopA','OPEN')", merchantId, merchantId);
        db.update("INSERT INTO shops(id,merchant_id,shop_name,status) VALUES(?,?,'shopB','OPEN')", otherMerchantId, otherMerchantId);
        db.update("""
                INSERT INTO orders(id,order_no,user_id,shop_id,total_amount,status,payment_status,created_at,settlement_mode)
                VALUES(?,?,?,?,100.00,'COMPLETED','PAID',CURRENT_TIMESTAMP,'LEGACY')
                """, legacyOrderId, "RFO-" + legacyOrderId, userId, merchantId);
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

    @Test
    void concurrentMerchantAndAdminDecisionsReturnConflictNotForbidden() throws Exception {
        RefundRequest req = refundService.create(userId, legacyOrderId,
                new CreateRefundRequest(new BigDecimal("50.00"), "少送餐品", List.of()));

        List<Integer> statuses = runConcurrently(2, idx -> {
            try {
                if (idx == 0) {
                    return mvc.perform(patch("/api/v1/merchant/refunds/" + req.getId())
                                    .header("Authorization", token(merchantId, "MERCHANT"))
                                    .contentType("application/json")
                                    .content(json.writeValueAsBytes(Map.of("status", "APPROVED"))))
                            .andReturn().getResponse().getStatus();
                } else {
                    return mvc.perform(patch("/api/v1/admin/refunds/" + req.getId())
                                    .header("Authorization", token(1L, "ADMIN"))
                                    .contentType("application/json")
                                    .content(json.writeValueAsBytes(Map.of("status", "REJECTED"))))
                            .andReturn().getResponse().getStatus();
                }
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });

        assertThat(statuses).containsExactlyInAnyOrder(200, 409);
        assertThat(statuses).doesNotContain(403);
    }

    @Test
    void foreignMerchantAlwaysGets403EvenOnAlreadyDecidedRefund() throws Exception {
        RefundRequest req = refundService.create(userId, legacyOrderId,
                new CreateRefundRequest(new BigDecimal("30.00"), "餐损", List.of()));

        // Foreign merchant on PENDING -> 403
        mvc.perform(patch("/api/v1/merchant/refunds/" + req.getId())
                        .header("Authorization", token(otherMerchantId, "MERCHANT"))
                        .contentType("application/json")
                        .content(json.writeValueAsBytes(Map.of("status", "APPROVED"))))
                .andExpect(status().isForbidden());

        // Legitimate merchant approves -> 200
        mvc.perform(patch("/api/v1/merchant/refunds/" + req.getId())
                        .header("Authorization", token(merchantId, "MERCHANT"))
                        .contentType("application/json")
                        .content(json.writeValueAsBytes(Map.of("status", "APPROVED"))))
                .andExpect(status().isOk());

        // Foreign merchant on APPROVED -> MUST still be 403 (no status leak!)
        mvc.perform(patch("/api/v1/merchant/refunds/" + req.getId())
                        .header("Authorization", token(otherMerchantId, "MERCHANT"))
                        .contentType("application/json")
                        .content(json.writeValueAsBytes(Map.of("status", "REJECTED"))))
                .andExpect(status().isForbidden());

        // Legitimate merchant retrying on APPROVED -> 409
        mvc.perform(patch("/api/v1/merchant/refunds/" + req.getId())
                        .header("Authorization", token(merchantId, "MERCHANT"))
                        .contentType("application/json")
                        .content(json.writeValueAsBytes(Map.of("status", "REJECTED"))))
                .andExpect(status().isConflict());
    }

    @Test
    void concurrentV1RefundCreationCannotExceedOrderTotalAndRejectedAllowsReapply() throws Exception {
        List<Integer> statuses = runConcurrently(6, idx -> {
            try {
                return mvc.perform(post("/api/v1/orders/" + legacyOrderId + "/refunds")
                                .header("Authorization", token(userId, "CUSTOMER"))
                                .contentType("application/json")
                                .content(json.writeValueAsBytes(Map.of("amount", 60.00, "reason", "partial-" + idx))))
                        .andReturn().getResponse().getStatus();
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });

        assertThat(statuses.stream().filter(s -> s == 200).count()).isEqualTo(1);
        assertThat(statuses.stream().filter(s -> s == 409).count()).isEqualTo(5);

        // Reject the 60.00 refund, then customer can re-apply for full 100.00
        Long refundId = db.queryForObject("SELECT id FROM refund_requests WHERE order_id=?", Long.class, legacyOrderId);
        refundService.merchantDecide(merchantId, refundId, "REJECTED");

        mvc.perform(post("/api/v1/orders/" + legacyOrderId + "/refunds")
                        .header("Authorization", token(userId, "CUSTOMER"))
                        .contentType("application/json")
                        .content(json.writeValueAsBytes(Map.of("amount", 100.00, "reason", "重新申请全额退款"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PENDING"));
    }

    @Test
    void refundBoundariesWalletGuardAndRbacAreEnforced() throws Exception {
        // Service null/scale guards
        assertThatThrownBy(() -> refundService.create(userId, legacyOrderId,
                new CreateRefundRequest(null, "reason", List.of())))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).status().value()).isEqualTo(400);
        assertThatThrownBy(() -> refundService.create(userId, legacyOrderId,
                new CreateRefundRequest(new BigDecimal("1.005"), "reason", List.of())))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).status().value()).isEqualTo(400);
        assertThatThrownBy(() -> refundService.create(userId, legacyOrderId,
                new CreateRefundRequest(BigDecimal.ONE, null, List.of())))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).status().value()).isEqualTo(400);

        // V1 refund on WALLET order rejected with 409
        long walletOrderId = IDS.incrementAndGet();
        db.update("""
                INSERT INTO orders(id,order_no,user_id,shop_id,total_amount,status,payment_status,created_at,settlement_mode)
                VALUES(?,?,?,?,50.00,'COMPLETED','PAID',CURRENT_TIMESTAMP,'WALLET')
                """, walletOrderId, "WFO-" + walletOrderId, userId, merchantId);
        mvc.perform(post("/api/v1/orders/" + walletOrderId + "/refunds")
                        .header("Authorization", token(userId, "CUSTOMER"))
                        .contentType("application/json")
                        .content(json.writeValueAsBytes(Map.of("amount", 10.00, "reason", "wrong mode"))))
                .andExpect(status().isConflict());

        // Pagination bounds & role isolation
        mvc.perform(get("/api/v1/admin/refunds").param("page", "0").header("Authorization", token(1L, "ADMIN")))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/admin/refunds").param("size", "101").header("Authorization", token(1L, "ADMIN")))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/admin/refunds").header("Authorization", token(userId, "CUSTOMER")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/merchant/refunds").header("Authorization", token(userId, "CUSTOMER")))
                .andExpect(status().isForbidden());
    }
}

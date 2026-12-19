package cn.edu.tju.takeout.review;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import cn.edu.tju.takeout.auth.JwtService;
import cn.edu.tju.takeout.order.OrderMapper;
import cn.edu.tju.takeout.points.PointService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ReviewIntegrationTest {
    private static final String URL = "/api/v2/orders/910001/review";
    private static final String BODY = "{\"rating\":4,\"content\":\"好吃\"}";
    @Autowired MockMvc mvc;
    @Autowired JwtService jwt;
    @Autowired OrderMapper orders;
    @Autowired JdbcTemplate db;
    @Autowired ReviewRewardTask task;
    @Autowired PointService points;
    private String token;

    @BeforeEach
    void prepare() {
        token = "Bearer " + jwt.issue("910001", "CUSTOMER");
        db.update("INSERT INTO users(id,username,phone,password_hash,nickname,created_at) "
                + "VALUES(910001,'reviewer','13900009001','test','customer',CURRENT_TIMESTAMP)");
        db.update("INSERT INTO merchants(id,merchant_name,phone,password_hash,business_scope,created_at) "
                + "VALUES(910001,'reviewshop','13900009002','test','food',CURRENT_TIMESTAMP)");
        db.update("INSERT INTO shops(id,merchant_id,shop_name,status) VALUES(910001,910001,'shop','OPEN')");
        db.update("INSERT INTO orders(id,order_no,user_id,shop_id,total_amount,status,payment_status,created_at) "
                + "VALUES(910001,'review-test',910001,910001,10,'COMPLETED','PAID',CURRENT_TIMESTAMP)");
    }

    @Test
    void publishesOnceAndRewardsOnce() throws Exception {
        mvc.perform(get(URL).header("Authorization", token)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data").doesNotExist());
        for (int i = 0; i < 2; i++) {
            mvc.perform(post(URL).header("Authorization", token).contentType("application/json").content(BODY))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.data.rating").value(4));
        }
        mvc.perform(post(URL).header("Authorization", token).contentType("application/json").content(BODY.replace("4","1")))
                .andExpect(status().isConflict());
        mvc.perform(get(URL).header("Authorization", token)).andExpect(jsonPath("$.data.content").value("好吃"));
        mvc.perform(get("/api/v2/shops/910001/reviews")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1)).andExpect(jsonPath("$.data.averageRating").value(4.0))
                .andExpect(jsonPath("$.data.items[0].userId").doesNotExist())
                .andExpect(jsonPath("$.data.items[0].orderId").doesNotExist());
        assertThat(points.summary(910001).availablePoints()).isZero();
        task.dispatch();
        task.dispatch();
        assertThat(points.summary(910001).availablePoints()).isEqualTo(5);
    }

    @Test
    void rejectsInvalidRatingWrongOwnerAndUnfinishedOrders() throws Exception {
        mvc.perform(get(URL)).andExpect(status().isUnauthorized());
        mvc.perform(get(URL).header("Authorization","Bearer " + jwt.issue("910001","MERCHANT")))
                .andExpect(status().isForbidden());
        mvc.perform(post(URL).header("Authorization","Bearer " + jwt.issue("910002","CUSTOMER"))
                .contentType("application/json").content(BODY)).andExpect(status().isForbidden());
        for (String invalid : new String[]{"0","6","4.5"}) {
            mvc.perform(post(URL).header("Authorization", token).contentType("application/json")
                    .content(BODY.replace("4",invalid))).andExpect(status().isBadRequest());
        }
        assertThat(orders.transitionStatus(910001L, "COMPLETED", "DELIVERED")).isOne();
        mvc.perform(post(URL).header("Authorization", token).contentType("application/json").content(BODY))
                .andExpect(status().isConflict());
    }
}

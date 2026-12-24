package cn.edu.tju.takeout.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import cn.edu.tju.takeout.auth.JwtService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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
class DeliveryMapIntegrationTest {
    private static final String URL = "/api/v2/orders/910001/map";

    @Autowired MockMvc mvc;
    @Autowired JwtService jwt;
    @Autowired JdbcTemplate db;
    @Autowired ObjectMapper json;

    private String bearer(String userId, String role) {
        return "Bearer " + jwt.issue(userId, role);
    }

    @BeforeEach
    void prepare() {
        db.update("INSERT INTO users(id,username,phone,password_hash,nickname,created_at) "
                + "VALUES(910001,'mapuser','13900009101','test','map customer',CURRENT_TIMESTAMP)");
        db.update("INSERT INTO users(id,username,phone,password_hash,nickname,created_at) "
                + "VALUES(910002,'mapother','13900009102','test','other customer',CURRENT_TIMESTAMP)");
        db.update("INSERT INTO merchants(id,merchant_name,phone,password_hash,business_scope,created_at) "
                + "VALUES(910001,'mapshop','13900009103','test','food',CURRENT_TIMESTAMP)");
        db.update("INSERT INTO merchants(id,merchant_name,phone,password_hash,business_scope,created_at) "
                + "VALUES(910002,'othershop','13900009104','test','food',CURRENT_TIMESTAMP)");
        db.update("INSERT INTO shops(id,merchant_id,shop_name,status,shop_address) "
                + "VALUES(910001,910001,'地图测试店','OPEN','天津大学北洋园校区 诚园6斋')");
        db.update("INSERT INTO orders(id,order_no,user_id,shop_id,total_amount,status,payment_status,"
                + "delivery_address,paid_at,rider_id,created_at) "
                + "VALUES(910001,'map-order',910001,910001,10.00,'DELIVERING','PAID',"
                + "'天津大学北洋园校区 诚园8斋',CURRENT_TIMESTAMP,910003,CURRENT_TIMESTAMP)");
    }

    @Test
    void customerSeesStableMapWithStoreDestinationRouteAndRider() throws Exception {
        String body = mvc.perform(get(URL).header("Authorization", bearer("910001", "CUSTOMER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.orderId").value(910001))
                .andExpect(jsonPath("$.data.status").value("DELIVERING"))
                .andExpect(jsonPath("$.data.store.shopId").value(910001))
                .andExpect(jsonPath("$.data.store.name").value("地图测试店"))
                .andExpect(jsonPath("$.data.destination.x").isNumber())
                .andExpect(jsonPath("$.data.route").isArray())
                .andExpect(jsonPath("$.data.rider.progress").isNumber())
                .andExpect(jsonPath("$.data.etaMinutes").isNumber())
                .andReturn().getResponse().getContentAsString();

        JsonNode data = json.readTree(body).path("data");
        JsonNode route = data.path("route");
        assertThat(route.size()).isGreaterThanOrEqualTo(2);
        assertThat(route.get(0).path("x").asInt()).isEqualTo(data.path("store").path("x").asInt());
        assertThat(route.get(0).path("y").asInt()).isEqualTo(data.path("store").path("y").asInt());
        assertThat(route.get(route.size() - 1).path("x").asInt())
                .isEqualTo(data.path("destination").path("x").asInt());
        assertThat(route.get(route.size() - 1).path("y").asInt())
                .isEqualTo(data.path("destination").path("y").asInt());
        // 坐标落在示意路网的交叉点上
        assertThat(DeliveryMapService.ROAD_X).contains(data.path("store").path("x").asInt());
        assertThat(DeliveryMapService.ROAD_Y).contains(data.path("store").path("y").asInt());

        // 同一订单重复查询得到相同坐标与路线（确定性）
        String again = mvc.perform(get(URL).header("Authorization", bearer("910001", "CUSTOMER")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(json.readTree(again).path("data").path("route")).isEqualTo(route);
    }

    @Test
    void merchantOwnerAssignedRiderAndAdminCanReadMap() throws Exception {
        mvc.perform(get(URL).header("Authorization", bearer("910001", "MERCHANT")))
                .andExpect(status().isOk());
        mvc.perform(get(URL).header("Authorization", bearer("910003", "RIDER")))
                .andExpect(status().isOk());
        mvc.perform(get(URL).header("Authorization", bearer("910009", "ADMIN")))
                .andExpect(status().isOk());
    }

    @Test
    void strangersAreForbiddenAndAnonymousIsUnauthorized() throws Exception {
        mvc.perform(get(URL)).andExpect(status().isUnauthorized());
        mvc.perform(get(URL).header("Authorization", bearer("910002", "CUSTOMER")))
                .andExpect(status().isForbidden());
        mvc.perform(get(URL).header("Authorization", bearer("910002", "MERCHANT")))
                .andExpect(status().isForbidden());
        mvc.perform(get(URL).header("Authorization", bearer("910004", "RIDER")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v2/orders/999999/map").header("Authorization", bearer("910009", "ADMIN")))
                .andExpect(status().isNotFound());
    }

    @Test
    void unpaidOrderHasNoRiderOrEta() throws Exception {
        db.update("UPDATE orders SET status='CREATED', payment_status='UNPAID', paid_at=NULL, rider_id=NULL "
                + "WHERE id=910001");
        mvc.perform(get(URL).header("Authorization", bearer("910001", "CUSTOMER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CREATED"))
                .andExpect(jsonPath("$.data.rider").doesNotExist())
                .andExpect(jsonPath("$.data.etaMinutes").doesNotExist());
    }

    @Test
    void deliveredOrderShowsRiderAtDestination() throws Exception {
        db.update("UPDATE orders SET status='DELIVERED' WHERE id=910001");
        String body = mvc.perform(get(URL).header("Authorization", bearer("910001", "CUSTOMER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.rider.progress").value(1.0))
                .andReturn().getResponse().getContentAsString();
        JsonNode data = json.readTree(body).path("data");
        assertThat(data.path("rider").path("x").asInt()).isEqualTo(data.path("destination").path("x").asInt());
        assertThat(data.path("rider").path("y").asInt()).isEqualTo(data.path("destination").path("y").asInt());
        assertThat(data.path("etaMinutes").isNull() || data.path("etaMinutes").isMissingNode()).isTrue();
    }
}

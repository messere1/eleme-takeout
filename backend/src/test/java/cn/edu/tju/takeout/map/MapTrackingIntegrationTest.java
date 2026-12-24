package cn.edu.tju.takeout.map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import cn.edu.tju.takeout.auth.JwtService;
import cn.edu.tju.takeout.map.MapDtos.RiderLocationRequest;
import cn.edu.tju.takeout.rider.RiderService;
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
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:map_tracking_test;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE"
})
@AutoConfigureMockMvc
class MapTrackingIntegrationTest {
    private static final AtomicLong IDS = new AtomicLong(860000);

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate db;
    @Autowired JwtService jwt;
    @Autowired MapService mapService;
    @Autowired RiderService riderService;

    private long customerId;
    private long otherCustomerId;
    private long merchantId;
    private long otherMerchantId;
    private long shopId;
    private long otherShopId;
    private long riderId;
    private long otherRiderId;
    private long adminId;
    private long orderId;

    @BeforeEach
    void setUp() {
        customerId = IDS.incrementAndGet();
        otherCustomerId = IDS.incrementAndGet();
        merchantId = IDS.incrementAndGet();
        otherMerchantId = IDS.incrementAndGet();
        shopId = merchantId;
        otherShopId = otherMerchantId;
        riderId = IDS.incrementAndGet();
        otherRiderId = IDS.incrementAndGet();
        adminId = IDS.incrementAndGet();
        orderId = IDS.incrementAndGet();

        db.update("INSERT INTO users(id,username,phone,password_hash,nickname,address,created_at) VALUES(?,?,?,'h','买家A','天津大学鹏翔公寓',CURRENT_TIMESTAMP)",
                customerId, "map_u_" + customerId, "13961" + customerId);
        db.update("INSERT INTO users(id,username,phone,password_hash,nickname,address,created_at) VALUES(?,?,?,'h','买家B','其他地址',CURRENT_TIMESTAMP)",
                otherCustomerId, "map_u_" + otherCustomerId, "13962" + otherCustomerId);

        db.update("INSERT INTO merchants(id,merchant_name,phone,password_hash,business_scope,created_at) VALUES(?,?,?,'h','简餐',CURRENT_TIMESTAMP)",
                merchantId, "map_m_" + merchantId, "13963" + merchantId);
        db.update("INSERT INTO merchants(id,merchant_name,phone,password_hash,business_scope,created_at) VALUES(?,?,?,'h','饮品',CURRENT_TIMESTAMP)",
                otherMerchantId, "map_m_" + otherMerchantId, "13964" + otherMerchantId);

        db.update("INSERT INTO shops(id,merchant_id,shop_name,shop_address,status,lng,lat) VALUES(?,?,?,'卫津路92号学三食堂','OPEN',117.169500,39.108200)",
                shopId, merchantId, "北洋近店-" + shopId);
        db.update("INSERT INTO shops(id,merchant_id,shop_name,shop_address,status,lng,lat) VALUES(?,?,?,'鞍山西道188号','OPEN',117.186000,39.115500)",
                otherShopId, otherMerchantId, "北洋远店-" + shopId);

        db.update("INSERT INTO riders(id,rider_name,phone,password_hash,enabled) VALUES(?,?,?,'h',TRUE)",
                riderId, "map_r_" + riderId, "13965" + riderId);
        db.update("INSERT INTO riders(id,rider_name,phone,password_hash,enabled) VALUES(?,?,?,'h',TRUE)",
                otherRiderId, "map_r_" + otherRiderId, "13966" + otherRiderId);

        db.update("INSERT INTO administrators(id,username,password_hash,enabled) VALUES(?,?,'h',TRUE)",
                adminId, "map_adm_" + adminId);

        db.update("""
                INSERT INTO orders(id,order_no,user_id,shop_id,total_amount,status,address,recipient_name,
                  recipient_phone,delivery_address,payment_status,rider_id,created_at,shop_lng,shop_lat,delivery_lng,delivery_lat)
                VALUES(?,?,?,?,28.00,'DELIVERING','天津大学鹏翔公寓','买家A','13900001111','天津大学鹏翔公寓',
                  'PAID',?,CURRENT_TIMESTAMP,117.169500,39.108200,117.175200,39.111600)
                """, orderId, "MAP" + orderId, customerId, shopId, riderId);
    }

    private String bearer(long id, String role) {
        return "Bearer " + jwt.issue(Long.toString(id), role);
    }

    @Test
    void nearbyShopsSortsByDistanceAndValidatesCoordinates() throws Exception {
        mvc.perform(get("/api/v2/map/shops")
                        .param("lng", "117.170000")
                        .param("lat", "39.108500")
                        .param("keyword", "-" + shopId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].id").value(shopId))
                .andExpect(jsonPath("$.data[1].id").value(otherShopId))
                .andExpect(jsonPath("$.data[0].exact").value(true))
                .andExpect(jsonPath("$.data[0].distanceMeters").isNumber());

        mvc.perform(get("/api/v2/map/shops")
                        .param("lng", "210.0")
                        .param("lat", "39.1"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void merchantAndCustomerCanUpdateCoordinates() throws Exception {
        mvc.perform(put("/api/v2/map/merchant/shop")
                        .header("Authorization", bearer(merchantId, "MERCHANT"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "lng", 117.171234, "lat", 39.109876, "address", "天津大学新园村"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.lng").value(117.171234))
                .andExpect(jsonPath("$.data.lat").value(39.109876))
                .andExpect(jsonPath("$.data.exact").value(true));

        mvc.perform(put("/api/v2/map/users/me")
                        .header("Authorization", bearer(customerId, "CUSTOMER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "lng", 117.174321, "lat", 39.112345, "address", "天津大学第25教学楼"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.lng").value(117.174321))
                .andExpect(jsonPath("$.data.address").value("天津大学第25教学楼"));
    }

    @Test
    void riderReportUpdatesTrackingAndEnforcesOwnershipAndPrivacyWindow() throws Exception {
        // 骑手上报位置
        mvc.perform(post("/api/v2/map/rider/location")
                        .header("Authorization", bearer(riderId, "RIDER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "orderId", orderId,
                                "lng", 117.172100,
                                "lat", 39.109600,
                                "speed", 5.2,
                                "heading", 48.5))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.lng").value(117.1721));

        // 顾客、商家、管理员均可查看实时位置
        mvc.perform(get("/api/v2/map/orders/{id}/tracking", orderId)
                        .header("Authorization", bearer(customerId, "CUSTOMER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.trackingActive").value(true))
                .andExpect(jsonPath("$.data.riderLocation.lng").value(117.1721))
                .andExpect(jsonPath("$.data.track.length()").value(1));

        mvc.perform(get("/api/v2/map/orders/{id}/tracking", orderId)
                        .header("Authorization", bearer(merchantId, "MERCHANT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.riderLocation.lat").value(39.1096));

        mvc.perform(get("/api/v2/map/orders/{id}/tracking", orderId)
                        .header("Authorization", bearer(adminId, "ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.trackingActive").value(true));

        // 越权隔离：其他顾客、其他商家、其他骑手一律 403
        mvc.perform(get("/api/v2/map/orders/{id}/tracking", orderId)
                        .header("Authorization", bearer(otherCustomerId, "CUSTOMER")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v2/map/orders/{id}/tracking", orderId)
                        .header("Authorization", bearer(otherMerchantId, "MERCHANT")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v2/map/orders/{id}/tracking", orderId)
                        .header("Authorization", bearer(otherRiderId, "RIDER")))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v2/map/rider/location")
                        .header("Authorization", bearer(otherRiderId, "RIDER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "orderId", orderId, "lng", 117.172, "lat", 39.109))))
                .andExpect(status().isForbidden());

        // 模拟推进
        mvc.perform(post("/api/v2/map/rider/orders/{id}/simulate", orderId)
                        .header("Authorization", bearer(riderId, "RIDER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("progressPercent", 65))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.track.length()").value(2));

        // 骑手送达后，隐私窗口生效：隐藏 riderLocation，保留历史轨迹
        riderService.deliver(riderId, orderId);
        mvc.perform(get("/api/v2/map/orders/{id}/tracking", orderId)
                        .header("Authorization", bearer(customerId, "CUSTOMER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DELIVERED"))
                .andExpect(jsonPath("$.data.trackingActive").value(false))
                .andExpect(jsonPath("$.data.riderLocation").doesNotExist())
                .andExpect(jsonPath("$.data.track.length()").value(2));
    }

    @Test
    void concurrentRiderLocationReportsUpsertWithoutErrors() throws Exception {
        int threads = 8;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CyclicBarrier barrier = new CyclicBarrier(threads);
        List<Future<Throwable>> futures = new ArrayList<>();
        try {
            for (int i = 0; i < threads; i++) {
                final int idx = i;
                Callable<Throwable> task = () -> {
                    barrier.await(5, TimeUnit.SECONDS);
                    try {
                        mapService.reportRiderLocation(riderId, new RiderLocationRequest(
                                orderId,
                                BigDecimal.valueOf(117.170000 + idx * 0.0005),
                                BigDecimal.valueOf(39.108500 + idx * 0.0004),
                                BigDecimal.valueOf(4.5),
                                BigDecimal.valueOf(90),
                                BigDecimal.valueOf(10)));
                        return null;
                    } catch (Throwable t) {
                        return t;
                    }
                };
                futures.add(pool.submit(task));
            }
            for (Future<Throwable> f : futures) {
                assertThat(f.get(10, TimeUnit.SECONDS)).isNull();
            }
        } finally {
            pool.shutdownNow();
        }
        Integer count = db.queryForObject(
                "SELECT COUNT(*) FROM rider_locations WHERE rider_id = ?", Integer.class, riderId);
        assertThat(count).isEqualTo(1);
    }
}

package cn.edu.tju.takeout.map;

import cn.edu.tju.takeout.map.MapDtos.RiderPointView;
import cn.edu.tju.takeout.map.MapDtos.TrackPointView;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class MapRepository {
    private final JdbcTemplate jdbc;

    public MapRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<ShopLocationRow> listOpenShops() {
        return jdbc.query("""
                SELECT s.id, s.shop_name, s.notice, s.status, s.shop_address, s.image_url, s.lng, s.lat
                FROM shops s
                JOIN merchants m ON m.id = s.merchant_id
                WHERE s.status = 'OPEN' AND m.enabled = TRUE
                ORDER BY s.id DESC
                """, (rs, i) -> toShopRow(rs));
    }

    public Optional<ShopLocationRow> findShopById(long shopId) {
        List<ShopLocationRow> rows = jdbc.query("""
                SELECT id, shop_name, notice, status, shop_address, image_url, lng, lat
                FROM shops WHERE id = ?
                """, (rs, i) -> toShopRow(rs), shopId);
        return rows.stream().findFirst();
    }

    public Optional<ShopLocationRow> findShopByMerchantId(long merchantId) {
        List<ShopLocationRow> rows = jdbc.query("""
                SELECT id, shop_name, notice, status, shop_address, image_url, lng, lat
                FROM shops WHERE merchant_id = ?
                """, (rs, i) -> toShopRow(rs), merchantId);
        return rows.stream().findFirst();
    }

    public int updateShopLocationByMerchantId(long merchantId, BigDecimal lng, BigDecimal lat, String address) {
        if (address != null && !address.isBlank()) {
            return jdbc.update(
                    "UPDATE shops SET lng = ?, lat = ?, shop_address = ? WHERE merchant_id = ?",
                    lng, lat, address.trim(), merchantId);
        }
        return jdbc.update(
                "UPDATE shops SET lng = ?, lat = ? WHERE merchant_id = ?",
                lng, lat, merchantId);
    }

    public Optional<UserLocationRow> findUserLocation(long userId) {
        List<UserLocationRow> rows = jdbc.query("""
                SELECT id, address, address_lng, address_lat
                FROM users WHERE id = ?
                """, (rs, i) -> new UserLocationRow(
                rs.getLong("id"),
                rs.getString("address"),
                rs.getBigDecimal("address_lng"),
                rs.getBigDecimal("address_lat")
        ), userId);
        return rows.stream().findFirst();
    }

    public int updateUserLocation(long userId, BigDecimal lng, BigDecimal lat, String address) {
        if (address != null && !address.isBlank()) {
            return jdbc.update(
                    "UPDATE users SET address_lng = ?, address_lat = ?, address = ? WHERE id = ?",
                    lng, lat, address.trim(), userId);
        }
        return jdbc.update(
                "UPDATE users SET address_lng = ?, address_lat = ? WHERE id = ?",
                lng, lat, userId);
    }

    public void snapshotOrderCoordinates(
            long orderId, BigDecimal shopLng, BigDecimal shopLat, BigDecimal deliveryLng, BigDecimal deliveryLat) {
        jdbc.update("""
                UPDATE orders
                SET shop_lng = COALESCE(shop_lng, ?),
                    shop_lat = COALESCE(shop_lat, ?),
                    delivery_lng = COALESCE(delivery_lng, ?),
                    delivery_lat = COALESCE(delivery_lat, ?)
                WHERE id = ?
                """, shopLng, shopLat, deliveryLng, deliveryLat, orderId);
    }

    public Optional<OrderMapContext> findOrderContext(long orderId) {
        List<OrderMapContext> rows = jdbc.query("""
                SELECT o.id, o.order_no, o.status, o.user_id, o.shop_id, o.rider_id,
                       COALESCE(o.delivery_address, o.address) AS delivery_address,
                       o.shop_lng, o.shop_lat, o.delivery_lng, o.delivery_lat,
                       s.merchant_id, s.shop_name, s.shop_address,
                       s.lng AS current_shop_lng, s.lat AS current_shop_lat,
                       u.address_lng AS user_lng, u.address_lat AS user_lat,
                       r.rider_name, r.phone AS rider_phone
                FROM orders o
                JOIN shops s ON s.id = o.shop_id
                JOIN users u ON u.id = o.user_id
                LEFT JOIN riders r ON r.id = o.rider_id
                WHERE o.id = ?
                """, (rs, i) -> new OrderMapContext(
                rs.getLong("id"),
                rs.getString("order_no"),
                rs.getString("status"),
                rs.getLong("user_id"),
                rs.getLong("shop_id"),
                rs.getObject("rider_id", Long.class),
                rs.getLong("merchant_id"),
                rs.getString("shop_name"),
                rs.getString("shop_address"),
                rs.getString("delivery_address"),
                rs.getBigDecimal("shop_lng"),
                rs.getBigDecimal("shop_lat"),
                rs.getBigDecimal("current_shop_lng"),
                rs.getBigDecimal("current_shop_lat"),
                rs.getBigDecimal("delivery_lng"),
                rs.getBigDecimal("delivery_lat"),
                rs.getBigDecimal("user_lng"),
                rs.getBigDecimal("user_lat"),
                rs.getString("rider_name"),
                rs.getString("rider_phone")
        ), orderId);
        return rows.stream().findFirst();
    }

    public Optional<Long> findLatestDeliveringOrderId(long riderId) {
        List<Long> ids = jdbc.query("""
                SELECT id FROM orders
                WHERE rider_id = ? AND status = 'DELIVERING'
                ORDER BY created_at DESC, id DESC
                LIMIT 1
                """, (rs, i) -> rs.getLong(1), riderId);
        return ids.stream().findFirst();
    }

    public void upsertRiderLocation(
            long riderId, Long orderId, BigDecimal lng, BigDecimal lat,
            BigDecimal speed, BigDecimal heading, BigDecimal accuracy, Instant now) {
        Timestamp ts = Timestamp.from(now);
        int updated = jdbc.update("""
                UPDATE rider_locations
                SET order_id = ?, lng = ?, lat = ?, speed = ?, heading = ?, accuracy = ?, updated_at = ?
                WHERE rider_id = ?
                """, orderId, lng, lat, speed, heading, accuracy, ts, riderId);
        if (updated > 0) {
            return;
        }
        try {
            jdbc.update("""
                    INSERT INTO rider_locations(rider_id, order_id, lng, lat, speed, heading, accuracy, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                    """, riderId, orderId, lng, lat, speed, heading, accuracy, ts);
        } catch (DataIntegrityViolationException concurrentInsert) {
            jdbc.update("""
                    UPDATE rider_locations
                    SET order_id = ?, lng = ?, lat = ?, speed = ?, heading = ?, accuracy = ?, updated_at = ?
                    WHERE rider_id = ?
                    """, orderId, lng, lat, speed, heading, accuracy, ts, riderId);
        }
    }

    public Optional<RiderPointView> findRiderLocation(long riderId) {
        List<RiderPointView> rows = jdbc.query("""
                SELECT rider_id, order_id, lng, lat, speed, heading, accuracy, updated_at
                FROM rider_locations WHERE rider_id = ?
                """, (rs, i) -> new RiderPointView(
                rs.getLong("rider_id"),
                rs.getObject("order_id", Long.class),
                rs.getBigDecimal("lng"),
                rs.getBigDecimal("lat"),
                rs.getBigDecimal("speed"),
                rs.getBigDecimal("heading"),
                rs.getBigDecimal("accuracy"),
                rs.getTimestamp("updated_at").toInstant()
        ), riderId);
        return rows.stream().findFirst();
    }

    public Optional<TrackPointView> findLatestTrackPoint(long orderId) {
        List<TrackPointView> rows = jdbc.query("""
                SELECT lng, lat, recorded_at FROM order_delivery_tracks
                WHERE order_id = ?
                ORDER BY recorded_at DESC, id DESC
                LIMIT 1
                """, (rs, i) -> new TrackPointView(
                rs.getBigDecimal("lng"),
                rs.getBigDecimal("lat"),
                rs.getTimestamp("recorded_at").toInstant()
        ), orderId);
        return rows.stream().findFirst();
    }

    public void appendTrackPoint(long orderId, long riderId, BigDecimal lng, BigDecimal lat, Instant now) {
        jdbc.update("""
                INSERT INTO order_delivery_tracks(order_id, rider_id, lng, lat, recorded_at)
                VALUES (?, ?, ?, ?, ?)
                """, orderId, riderId, lng, lat, Timestamp.from(now));
    }

    public List<TrackPointView> findOrderTrack(long orderId, int limit) {
        return jdbc.query("""
                SELECT lng, lat, recorded_at FROM order_delivery_tracks
                WHERE order_id = ?
                ORDER BY recorded_at ASC, id ASC
                LIMIT ?
                """, (rs, i) -> new TrackPointView(
                rs.getBigDecimal("lng"),
                rs.getBigDecimal("lat"),
                rs.getTimestamp("recorded_at").toInstant()
        ), orderId, limit);
    }

    private ShopLocationRow toShopRow(ResultSet rs) throws SQLException {
        return new ShopLocationRow(
                rs.getLong("id"),
                rs.getString("shop_name"),
                rs.getString("notice"),
                rs.getString("status"),
                rs.getString("shop_address"),
                rs.getString("image_url"),
                rs.getBigDecimal("lng"),
                rs.getBigDecimal("lat")
        );
    }

    public record ShopLocationRow(
            Long id, String shopName, String notice, String status,
            String shopAddress, String imageUrl, BigDecimal lng, BigDecimal lat
    ) {}

    public record UserLocationRow(
            Long id, String address, BigDecimal lng, BigDecimal lat
    ) {}

    public record OrderMapContext(
            Long id, String orderNo, String status, Long userId, Long shopId, Long riderId,
            Long merchantId, String shopName, String shopAddress, String deliveryAddress,
            BigDecimal shopLng, BigDecimal shopLat,
            BigDecimal currentShopLng, BigDecimal currentShopLat,
            BigDecimal deliveryLng, BigDecimal deliveryLat,
            BigDecimal userLng, BigDecimal userLat,
            String riderName, String riderPhone
    ) {}
}

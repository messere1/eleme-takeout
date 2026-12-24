package cn.edu.tju.takeout.map;

import cn.edu.tju.takeout.common.BusinessException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/**
 * 地理坐标校验、Haversine 距离估算与天津大学卫津路校区默认坐标（GCJ-02）。
 */
public final class GeoMath {
    private static final double EARTH_RADIUS_METERS = 6_371_000.0;
    public static final BigDecimal DEFAULT_CENTER_LNG = new BigDecimal("117.171500");
    public static final BigDecimal DEFAULT_CENTER_LAT = new BigDecimal("39.109500");

    private GeoMath() {}

    public static void validateCoordinates(BigDecimal lng, BigDecimal lat) {
        if (lng == null || lat == null) {
            throw BusinessException.validation("经度和纬度不能为空");
        }
        double lngVal = lng.doubleValue();
        double latVal = lat.doubleValue();
        if (!Double.isFinite(lngVal) || !Double.isFinite(latVal)) {
            throw BusinessException.validation("经纬度格式无效");
        }
        if (lngVal < -180.0 || lngVal > 180.0 || latVal < -90.0 || latVal > 90.0) {
            throw BusinessException.validation("经纬度超出合法范围");
        }
    }

    public static BigDecimal scale6(BigDecimal value) {
        return value.setScale(6, RoundingMode.HALF_UP);
    }

    public static BigDecimal scale6(double value) {
        return BigDecimal.valueOf(value).setScale(6, RoundingMode.HALF_UP);
    }

    public static int distanceMeters(double lng1, double lat1, double lng2, double lat2) {
        double radLat1 = Math.toRadians(lat1);
        double radLat2 = Math.toRadians(lat2);
        double dLat = radLat2 - radLat1;
        double dLng = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(radLat1) * Math.cos(radLat2) * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        return (int) Math.round(EARTH_RADIUS_METERS * c);
    }

    /** 按电动车平均 15 km/h（250 m/min）估算送达时间，含取餐/交接基础缓冲。 */
    public static int estimateMinutes(int distanceMeters, boolean delivering) {
        int rideMinutes = (int) Math.ceil(Math.max(0, distanceMeters) / 250.0);
        int buffer = delivering ? 2 : 8;
        return Math.max(3, rideMinutes + buffer);
    }

    /** 计算从 (lng1, lat1) 指向 (lng2, lat2) 的正北顺时针航向角（0~360°）。 */
    public static BigDecimal bearingDegrees(double lng1, double lat1, double lng2, double lat2) {
        double dLng = Math.toRadians(lng2 - lng1);
        double y = Math.sin(dLng) * Math.cos(Math.toRadians(lat2));
        double x = Math.cos(Math.toRadians(lat1)) * Math.sin(Math.toRadians(lat2))
                - Math.sin(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.cos(dLng);
        double brng = (Math.toDegrees(Math.atan2(y, x)) + 360.0) % 360.0;
        return BigDecimal.valueOf(brng).setScale(2, RoundingMode.HALF_UP);
    }

    public static Coord defaultShopCoord(long shopId) {
        double lng = 117.167500 + (Math.floorMod(shopId, 7) * 0.001450);
        double lat = 39.106200 + (Math.floorMod(shopId * 3, 7) * 0.001180);
        return new Coord(scale6(lng), scale6(lat));
    }

    public static Coord defaultDeliveryCoord(long seed) {
        double lng = 117.171200 + (Math.floorMod(seed, 5) * 0.001100);
        double lat = 39.110400 + (Math.floorMod(seed * 2 + 1, 5) * 0.000950);
        return new Coord(scale6(lng), scale6(lat));
    }

    /** 生成带轻微弯折的路线插值点（用于 PC 端模拟配送推进与离线兜底折线）。 */
    public static List<Coord> interpolateRoute(Coord from, Coord to, int segments) {
        int n = Math.max(2, segments);
        List<Coord> points = new ArrayList<>(n + 1);
        double x1 = from.lng().doubleValue();
        double y1 = from.lat().doubleValue();
        double x2 = to.lng().doubleValue();
        double y2 = to.lat().doubleValue();
        double dx = x2 - x1;
        double dy = y2 - y1;
        // 垂直法向偏移，模拟校园道路转弯
        double bendX = -dy * 0.14;
        double bendY = dx * 0.14;
        for (int i = 0; i <= n; i++) {
            double t = (double) i / n;
            double curve = Math.sin(Math.PI * t);
            double lng = x1 + dx * t + bendX * curve;
            double lat = y1 + dy * t + bendY * curve;
            points.add(new Coord(scale6(lng), scale6(lat)));
        }
        return points;
    }

    public record Coord(BigDecimal lng, BigDecimal lat) {}
}

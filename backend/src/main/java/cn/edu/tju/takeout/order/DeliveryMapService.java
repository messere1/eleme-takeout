package cn.edu.tju.takeout.order;

import cn.edu.tju.takeout.auth.UserPrincipal;
import cn.edu.tju.takeout.common.BusinessException;
import cn.edu.tju.takeout.order.DeliveryMapView.Point;
import cn.edu.tju.takeout.order.DeliveryMapView.Rider;
import cn.edu.tju.takeout.order.DeliveryMapView.Store;
import cn.edu.tju.takeout.shop.Shop;
import cn.edu.tju.takeout.shop.ShopMapper;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 订单配送地图：按地址与订单状态稳定推演门店、收货点、路线与骑手位置。
 *
 * <p>课程环境没有真实地图 SDK 与定位数据，服务端使用 800×560 的示意地图空间：
 * 门店与收货点落在同一套路网交点上（地址 → FNV-1a 哈希 → 交点），路线沿路网行进。
 * 同一地址与订单状态每次查询结果一致；骑手进度按付款时间与配送窗口推算。
 * 坐标是示意值，不是真实经纬度。
 */
@Service
class DeliveryMapService {
    static final int[] ROAD_X = {70, 190, 320, 450, 590, 730};
    static final int[] ROAD_Y = {70, 180, 290, 400, 490};
    static final long DELIVERY_WINDOW_MS = 10 * 60 * 1000L;
    private static final long MASK = 0xFFFFFFFFL;
    private static final String STORE_SALT = "store";
    private static final String DEST_SALT = "dest";

    private final OrderMapper orders;
    private final ShopMapper shops;
    private final Clock clock;

    DeliveryMapService(OrderMapper orders, ShopMapper shops, Clock clock) {
        this.orders = orders;
        this.shops = shops;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public DeliveryMapView view(UserPrincipal actor, long orderId) {
        Order order = orders.findById(orderId)
                .orElseThrow(() -> BusinessException.notFound("订单不存在"));
        Shop shop = shops.findById(order.getShopId()).orElse(null);
        requireAccess(order, shop, actor);

        String storeLabel = firstText(
                shop == null ? null : shop.getShopAddress(),
                shop == null ? null : shop.getShopName(),
                "店铺 " + order.getShopId());
        String destLabel = firstText(order.getDeliveryAddress(), order.getAddress(), "收货地址");

        Point storePoint = pointFor(storeLabel, STORE_SALT);
        Point destPoint = pointFor(destLabel, DEST_SALT);
        if (storePoint.equals(destPoint)) {
            int xi = (indexOf(ROAD_X, destPoint.x()) + 2) % ROAD_X.length;
            int yi = (indexOf(ROAD_Y, destPoint.y()) + 1) % ROAD_Y.length;
            destPoint = new Point(ROAD_X[xi], ROAD_Y[yi]);
        }
        List<Point> route = buildRoute(storePoint, destPoint);

        Instant now = clock.instant();
        double progress = riderProgress(order, now);
        boolean riderVisible = "DELIVERING".equals(order.getStatus())
                || "DELIVERED".equals(order.getStatus()) || "COMPLETED".equals(order.getStatus());
        Rider rider = null;
        if (riderVisible) {
            Point pos = pointAt(route, progress);
            rider = new Rider(pos.x(), pos.y(), round(progress));
        }
        Integer eta = null;
        if ("DELIVERING".equals(order.getStatus())) {
            long remainMs = Math.round((1 - progress) * DELIVERY_WINDOW_MS);
            eta = (int) Math.max(1, (remainMs + 59_999) / 60_000);
        }

        Store store = new Store(
                shop == null ? order.getShopId() : shop.getId(),
                shop == null ? "店铺" : shop.getShopName(),
                shop == null || shop.getShopAddress() == null ? "" : shop.getShopAddress(),
                storePoint.x(), storePoint.y());

        return new DeliveryMapView(
                order.getId(), order.getOrderNo(), order.getStatus(), order.getPaymentStatus(),
                store, destPoint, route, rider, eta, now);
    }

    private void requireAccess(Order order, Shop shop, UserPrincipal actor) {
        if (actor == null) throw BusinessException.forbidden("无权访问该订单");
        String role = actor.role();
        if ("ADMIN".equals(role)) return;
        if ("MERCHANT".equals(role) && shop != null && shop.getMerchantId().equals(actor.userId())) return;
        if ("CUSTOMER".equals(role) && order.getUserId().equals(actor.userId())) return;
        if ("RIDER".equals(role) && order.getRiderId() != null && order.getRiderId().equals(actor.userId())) return;
        throw BusinessException.forbidden("无权访问该订单");
    }

    private static String firstText(String... values) {
        for (String v : values) {
            if (v != null && !v.isBlank()) return v;
        }
        return "";
    }

    private static int indexOf(int[] array, int value) {
        for (int i = 0; i < array.length; i++) {
            if (array[i] == value) return i;
        }
        return 0;
    }

    // ------------------------------------------------------------ 坐标推演

    static long hashText(String text) {
        long hash = 2166136261L;
        String source = text == null ? "" : text;
        for (int i = 0; i < source.length(); i++) {
            hash ^= source.charAt(i);
            hash = (hash * 16777619L) & MASK;
        }
        return hash;
    }

    private static double rand01(long seed) {
        long t = (seed + 0x6D2B79F5L) & MASK;
        t = ((t ^ (t >>> 15)) * (t | 1L)) & MASK;
        t = (t ^ ((t + (((t ^ (t >>> 7)) * (t | 61L)) & MASK)) & MASK)) & MASK;
        t = (t ^ (t >>> 14)) & MASK;
        return (double) t / 4294967296.0;
    }

    private static int pick(long seed, int length) {
        return Math.min(length - 1, (int) Math.floor(rand01(seed) * length));
    }

    static Point pointFor(String address, String salt) {
        long seed = hashText(salt + "|" + (address == null ? "" : address));
        int x = ROAD_X[pick(seed, ROAD_X.length)];
        int y = ROAD_Y[pick((seed ^ 0x9E3779B9L) & MASK, ROAD_Y.length)];
        return new Point(x, y);
    }

    static List<Point> buildRoute(Point start, Point end) {
        List<Point> points = new ArrayList<>();
        points.add(start);
        if (start.x() == end.x() || start.y() == end.y()) {
            points.add(end);
            return dedupe(points);
        }
        int low = Math.min(start.x(), end.x());
        int high = Math.max(start.x(), end.x());
        List<Integer> mids = new ArrayList<>();
        for (int x : ROAD_X) {
            if (x > low && x < high) mids.add(x);
        }
        if (!mids.isEmpty()) {
            long seed = hashText(start.x() + "," + start.y() + "," + end.x() + "," + end.y());
            int mid = mids.get((int) (seed % mids.size()));
            points.add(new Point(mid, start.y()));
            points.add(new Point(mid, end.y()));
            points.add(end);
        } else {
            points.add(new Point(end.x(), start.y()));
            points.add(end);
        }
        return dedupe(points);
    }

    private static List<Point> dedupe(List<Point> points) {
        List<Point> out = new ArrayList<>();
        for (Point p : points) {
            if (out.isEmpty() || !out.get(out.size() - 1).equals(p)) out.add(p);
        }
        return out;
    }

    static Point pointAt(List<Point> route, double ratio) {
        if (route.isEmpty()) return new Point(0, 0);
        if (route.size() == 1) return route.get(0);
        long total = routeLength(route);
        if (total == 0) return route.get(0);
        double clamped = Math.min(1, Math.max(0, ratio));
        double target = clamped * total;
        double walked = 0;
        for (int i = 1; i < route.size(); i++) {
            Point from = route.get(i - 1);
            Point to = route.get(i);
            long seg = Math.abs(to.x() - from.x()) + Math.abs(to.y() - from.y());
            if (walked + seg >= target) {
                double local = seg == 0 ? 0 : (target - walked) / seg;
                return new Point(
                        (int) Math.round(from.x() + (to.x() - from.x()) * local),
                        (int) Math.round(from.y() + (to.y() - from.y()) * local));
            }
            walked += seg;
        }
        return route.get(route.size() - 1);
    }

    private static long routeLength(List<Point> route) {
        long total = 0;
        for (int i = 1; i < route.size(); i++) {
            total += Math.abs(route.get(i).x() - route.get(i - 1).x())
                    + Math.abs(route.get(i).y() - route.get(i - 1).y());
        }
        return total;
    }

    // ------------------------------------------------------------ 骑手进度

    static double riderProgress(Order order, Instant now) {
        String status = order.getStatus();
        if ("COMPLETED".equals(status) || "DELIVERED".equals(status)) return 1;
        if (!"DELIVERING".equals(status)) return 0;
        Instant paidAt = toInstant(order.getPaidAt() != null ? order.getPaidAt() : order.getCreatedAt());
        if (paidAt == null) return 0.08;
        long elapsed = Math.max(0, now.toEpochMilli() - paidAt.toEpochMilli());
        return Math.min(0.97, 0.08 + 0.89 * Math.min(1.0, (double) elapsed / DELIVERY_WINDOW_MS));
    }

    private static Instant toInstant(LocalDateTime value) {
        return value == null ? null : value.atZone(ZoneId.systemDefault()).toInstant();
    }

    private static double round(double value) {
        return Math.round(value * 10000.0) / 10000.0;
    }
}

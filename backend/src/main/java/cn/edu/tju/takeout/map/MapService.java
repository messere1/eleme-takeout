package cn.edu.tju.takeout.map;

import cn.edu.tju.takeout.auth.UserPrincipal;
import cn.edu.tju.takeout.common.BusinessException;
import cn.edu.tju.takeout.common.ContactMask;
import cn.edu.tju.takeout.map.GeoMath.Coord;
import cn.edu.tju.takeout.map.MapDtos.LocationPointView;
import cn.edu.tju.takeout.map.MapDtos.LocationUpdateRequest;
import cn.edu.tju.takeout.map.MapDtos.OrderTrackingView;
import cn.edu.tju.takeout.map.MapDtos.RiderBriefView;
import cn.edu.tju.takeout.map.MapDtos.RiderLocationRequest;
import cn.edu.tju.takeout.map.MapDtos.RiderPointView;
import cn.edu.tju.takeout.map.MapDtos.ShopMapItemView;
import cn.edu.tju.takeout.map.MapDtos.TrackPointView;
import cn.edu.tju.takeout.map.MapRepository.OrderMapContext;
import cn.edu.tju.takeout.map.MapRepository.ShopLocationRow;
import cn.edu.tju.takeout.map.MapRepository.UserLocationRow;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Service
public class MapService {
    private static final int TRACK_SAMPLE_MIN_METERS = 15;
    private static final Duration TRACK_SAMPLE_MIN_INTERVAL = Duration.ofSeconds(10);
    private static final int MAX_TRACK_POINTS = 200;

    private final MapRepository repository;
    private final MapTrackingHub trackingHub;
    private final Clock clock;
    private final ConcurrentHashMap<Long, RiderPointView> hotRiderCache = new ConcurrentHashMap<>();

    public MapService(MapRepository repository, MapTrackingHub trackingHub, Clock clock) {
        this.repository = repository;
        this.trackingHub = trackingHub;
        this.clock = clock;
    }

    public List<ShopMapItemView> listNearbyShops(
            BigDecimal lng, BigDecimal lat, Double radiusKm, String keyword) {
        BigDecimal originLng = lng != null ? lng : GeoMath.DEFAULT_CENTER_LNG;
        BigDecimal originLat = lat != null ? lat : GeoMath.DEFAULT_CENTER_LAT;
        GeoMath.validateCoordinates(originLng, originLat);
        double maxMeters = (radiusKm != null && radiusKm > 0) ? radiusKm * 1000.0 : Double.MAX_VALUE;
        String kw = keyword == null ? "" : keyword.trim().toLowerCase(Locale.ROOT);

        return repository.listOpenShops().stream()
                .filter(s -> kw.isEmpty()
                        || (s.shopName() != null && s.shopName().toLowerCase(Locale.ROOT).contains(kw))
                        || (s.shopAddress() != null && s.shopAddress().toLowerCase(Locale.ROOT).contains(kw)))
                .map(s -> toShopItem(s, originLng.doubleValue(), originLat.doubleValue()))
                .filter(item -> item.distanceMeters() <= maxMeters)
                .sorted(Comparator.comparingInt(ShopMapItemView::distanceMeters).thenComparingLong(ShopMapItemView::id))
                .toList();
    }

    public LocationPointView getShopLocation(long shopId) {
        ShopLocationRow row = repository.findShopById(shopId)
                .orElseThrow(() -> BusinessException.notFound("店铺不存在"));
        return resolveShopPoint(row.id(), row.shopName(), row.shopAddress(), row.lng(), row.lat());
    }

    public LocationPointView getMerchantShopLocation(long merchantId) {
        ShopLocationRow row = repository.findShopByMerchantId(merchantId)
                .orElseThrow(() -> BusinessException.notFound("商家店铺不存在"));
        return resolveShopPoint(row.id(), row.shopName(), row.shopAddress(), row.lng(), row.lat());
    }

    @Transactional
    public LocationPointView updateMerchantShopLocation(long merchantId, LocationUpdateRequest request) {
        if (request == null) {
            throw BusinessException.validation("定位参数不能为空");
        }
        GeoMath.validateCoordinates(request.lng(), request.lat());
        BigDecimal lng = GeoMath.scale6(request.lng());
        BigDecimal lat = GeoMath.scale6(request.lat());
        int updated = repository.updateShopLocationByMerchantId(merchantId, lng, lat, request.address());
        if (updated == 0) {
            throw BusinessException.notFound("商家店铺不存在");
        }
        return getMerchantShopLocation(merchantId);
    }

    public LocationPointView getUserLocation(long userId) {
        UserLocationRow row = repository.findUserLocation(userId)
                .orElseThrow(() -> BusinessException.notFound("用户不存在"));
        boolean exact = row.lng() != null && row.lat() != null;
        Coord coord = exact ? new Coord(row.lng(), row.lat()) : GeoMath.defaultDeliveryCoord(row.id());
        return new LocationPointView("收货地址", row.address(), coord.lng(), coord.lat(), exact);
    }

    @Transactional
    public LocationPointView updateUserLocation(long userId, LocationUpdateRequest request) {
        if (request == null) {
            throw BusinessException.validation("定位参数不能为空");
        }
        GeoMath.validateCoordinates(request.lng(), request.lat());
        BigDecimal lng = GeoMath.scale6(request.lng());
        BigDecimal lat = GeoMath.scale6(request.lat());
        int updated = repository.updateUserLocation(userId, lng, lat, request.address());
        if (updated == 0) {
            throw BusinessException.notFound("用户不存在");
        }
        return getUserLocation(userId);
    }

    public void snapshotOrderCoordinatesIfAvailable(long orderId, long shopId, long userId) {
        Optional<ShopLocationRow> shop = repository.findShopById(shopId);
        Optional<UserLocationRow> user = repository.findUserLocation(userId);
        BigDecimal shopLng = shop.map(ShopLocationRow::lng).orElse(null);
        BigDecimal shopLat = shop.map(ShopLocationRow::lat).orElse(null);
        BigDecimal userLng = user.map(UserLocationRow::lng).orElse(null);
        BigDecimal userLat = user.map(UserLocationRow::lat).orElse(null);
        if (shopLng != null || userLng != null) {
            repository.snapshotOrderCoordinates(orderId, shopLng, shopLat, userLng, userLat);
        }
    }

    @Transactional
    public RiderPointView reportRiderLocation(long riderId, RiderLocationRequest request) {
        if (request == null) {
            throw BusinessException.validation("位置参数不能为空");
        }
        GeoMath.validateCoordinates(request.lng(), request.lat());
        BigDecimal lng = GeoMath.scale6(request.lng());
        BigDecimal lat = GeoMath.scale6(request.lat());
        BigDecimal speed = normalizeNonNegative(request.speed(), BigDecimal.ZERO);
        BigDecimal heading = normalizeHeading(request.heading());
        BigDecimal accuracy = request.accuracy() == null ? null : normalizeNonNegative(request.accuracy(), null);

        Long orderId = request.orderId();
        if (orderId != null) {
            OrderMapContext ctx = repository.findOrderContext(orderId)
                    .orElseThrow(() -> BusinessException.notFound("订单不存在"));
            if (!Long.valueOf(riderId).equals(ctx.riderId())) {
                throw forbidden("只能上报自己承接的配送订单位置");
            }
            if (!"DELIVERING".equals(ctx.status())) {
                throw BusinessException.conflict("仅配送中的订单允许上报骑手实时位置");
            }
        } else {
            orderId = repository.findLatestDeliveringOrderId(riderId).orElse(null);
        }

        Instant now = clock.instant();
        repository.upsertRiderLocation(riderId, orderId, lng, lat, speed, heading, accuracy, now);
        RiderPointView point = new RiderPointView(riderId, orderId, lng, lat, speed, heading, accuracy, now);
        hotRiderCache.put(riderId, point);

        if (orderId != null) {
            maybeAppendTrack(orderId, riderId, lng, lat, now);
            Optional<OrderMapContext> updatedCtx = repository.findOrderContext(orderId);
            updatedCtx.ifPresent(ctx -> trackingHub.publish(ctx.id(), buildTrackingView(ctx)));
        }
        return point;
    }

    /**
     * 演示/调试模式：沿店铺到收货点的折线推进骑手位置，方便无手机 GPS 时体验实时追踪。
     */
    @Transactional
    public OrderTrackingView simulateRiderMove(long riderId, long orderId, Integer progressPercent) {
        OrderMapContext ctx = repository.findOrderContext(orderId)
                .orElseThrow(() -> BusinessException.notFound("订单不存在"));
        if (!Long.valueOf(riderId).equals(ctx.riderId())) {
            throw forbidden("无权操作该订单的骑手模拟位置");
        }
        if (!"DELIVERING".equals(ctx.status())) {
            throw BusinessException.conflict("仅配送中的订单支持模拟位置推进");
        }

        LocationPointView shop = resolveOrderShopPoint(ctx);
        LocationPointView delivery = resolveOrderDeliveryPoint(ctx);
        List<Coord> route = GeoMath.interpolateRoute(
                new Coord(shop.lng(), shop.lat()),
                new Coord(delivery.lng(), delivery.lat()),
                20);

        int targetIndex;
        if (progressPercent != null) {
            int clamped = Math.max(0, Math.min(100, progressPercent));
            targetIndex = (int) Math.round((clamped / 100.0) * (route.size() - 1));
        } else {
            int currentCount = repository.findOrderTrack(orderId, MAX_TRACK_POINTS).size();
            targetIndex = Math.min(route.size() - 1, Math.max(1, currentCount * 2));
        }

        Coord target = route.get(targetIndex);
        Coord prev = route.get(Math.max(0, targetIndex - 1));
        BigDecimal heading = targetIndex > 0
                ? GeoMath.bearingDegrees(prev.lng().doubleValue(), prev.lat().doubleValue(),
                target.lng().doubleValue(), target.lat().doubleValue())
                : BigDecimal.ZERO;

        Instant now = clock.instant();
        BigDecimal speed = new BigDecimal("4.80");
        repository.upsertRiderLocation(riderId, orderId, target.lng(), target.lat(), speed, heading, new BigDecimal("8.00"), now);
        hotRiderCache.put(riderId, new RiderPointView(riderId, orderId, target.lng(), target.lat(), speed, heading, new BigDecimal("8.00"), now));
        repository.appendTrackPoint(orderId, riderId, target.lng(), target.lat(), now);

        OrderTrackingView snapshot = buildTrackingView(ctx);
        trackingHub.publish(orderId, snapshot);
        return snapshot;
    }

    public OrderTrackingView getOrderTracking(long orderId, UserPrincipal principal) {
        OrderMapContext ctx = requireAuthorizedOrder(orderId, principal);
        return buildTrackingView(ctx);
    }

    public SseEmitter subscribeOrderTracking(long orderId, UserPrincipal principal) {
        OrderMapContext ctx = requireAuthorizedOrder(orderId, principal);
        OrderTrackingView initial = buildTrackingView(ctx);
        return trackingHub.subscribe(orderId, initial);
    }

    public void notifyOrderStatusChanged(long orderId) {
        if (trackingHub.subscriberCount(orderId) == 0) {
            return;
        }
        repository.findOrderContext(orderId)
                .ifPresent(ctx -> trackingHub.publish(orderId, buildTrackingView(ctx)));
    }

    private OrderMapContext requireAuthorizedOrder(long orderId, UserPrincipal principal) {
        OrderMapContext ctx = repository.findOrderContext(orderId)
                .orElseThrow(() -> BusinessException.notFound("订单不存在"));
        String role = principal.role();
        if ("ADMIN".equals(role)) {
            return ctx;
        }
        if ("CUSTOMER".equals(role) && Long.valueOf(principal.userId()).equals(ctx.userId())) {
            return ctx;
        }
        if ("MERCHANT".equals(role) && Long.valueOf(principal.userId()).equals(ctx.merchantId())) {
            return ctx;
        }
        if ("RIDER".equals(role)) {
            boolean mine = Long.valueOf(principal.userId()).equals(ctx.riderId());
            boolean openForClaim = "ACCEPTED".equals(ctx.status()) && ctx.riderId() == null;
            if (mine || openForClaim) {
                return ctx;
            }
        }
        throw forbidden("无权查看该订单的地图轨迹");
    }

    private OrderTrackingView buildTrackingView(OrderMapContext ctx) {
        LocationPointView shop = resolveOrderShopPoint(ctx);
        LocationPointView delivery = resolveOrderDeliveryPoint(ctx);
        boolean delivering = "DELIVERING".equals(ctx.status()) && ctx.riderId() != null;

        RiderBriefView riderBrief = ctx.riderId() == null ? null : new RiderBriefView(
                ctx.riderId(),
                ctx.riderName(),
                ContactMask.orderPhone(ctx.riderPhone())
        );

        // 隐私保护窗口：仅在 DELIVERING 期间返回骑手实时位置，送达/完成/取消后立即隐藏实时定位
        RiderPointView riderLocation = null;
        if (delivering) {
            riderLocation = resolveActiveRiderLocation(ctx.riderId(), ctx.id());
        }

        double fromLng = riderLocation != null ? riderLocation.lng().doubleValue() : shop.lng().doubleValue();
        double fromLat = riderLocation != null ? riderLocation.lat().doubleValue() : shop.lat().doubleValue();
        int distMeters = GeoMath.distanceMeters(fromLng, fromLat, delivery.lng().doubleValue(), delivery.lat().doubleValue());
        int etaMinutes = ("DELIVERED".equals(ctx.status()) || "COMPLETED".equals(ctx.status()) || "CANCELLED".equals(ctx.status()))
                ? 0
                : GeoMath.estimateMinutes(distMeters, delivering);

        List<TrackPointView> track = repository.findOrderTrack(ctx.id(), MAX_TRACK_POINTS);
        return new OrderTrackingView(
                ctx.id(),
                ctx.orderNo(),
                ctx.status(),
                delivering,
                shop,
                delivery,
                riderBrief,
                riderLocation,
                distMeters,
                etaMinutes,
                track
        );
    }

    private RiderPointView resolveActiveRiderLocation(long riderId, long orderId) {
        RiderPointView cached = hotRiderCache.get(riderId);
        if (cached != null && (cached.orderId() == null || cached.orderId().equals(orderId))) {
            return cached;
        }
        Optional<RiderPointView> fromDb = repository.findRiderLocation(riderId);
        if (fromDb.isPresent()) {
            RiderPointView point = fromDb.get();
            hotRiderCache.put(riderId, point);
            if (point.orderId() == null || point.orderId().equals(orderId)) {
                return point;
            }
        }
        return null;
    }

    private void maybeAppendTrack(long orderId, long riderId, BigDecimal lng, BigDecimal lat, Instant now) {
        Optional<TrackPointView> latest = repository.findLatestTrackPoint(orderId);
        if (latest.isEmpty()) {
            repository.appendTrackPoint(orderId, riderId, lng, lat, now);
            return;
        }
        TrackPointView prev = latest.get();
        int movedMeters = GeoMath.distanceMeters(
                prev.lng().doubleValue(), prev.lat().doubleValue(),
                lng.doubleValue(), lat.doubleValue());
        Duration elapsed = Duration.between(prev.recordedAt(), now);
        if (movedMeters >= TRACK_SAMPLE_MIN_METERS || !elapsed.minus(TRACK_SAMPLE_MIN_INTERVAL).isNegative()) {
            repository.appendTrackPoint(orderId, riderId, lng, lat, now);
        }
    }

    private ShopMapItemView toShopItem(ShopLocationRow s, double originLng, double originLat) {
        LocationPointView point = resolveShopPoint(s.id(), s.shopName(), s.shopAddress(), s.lng(), s.lat());
        int meters = GeoMath.distanceMeters(originLng, originLat, point.lng().doubleValue(), point.lat().doubleValue());
        BigDecimal km = BigDecimal.valueOf(meters / 1000.0).setScale(2, RoundingMode.HALF_UP);
        int eta = GeoMath.estimateMinutes(meters, false);
        return new ShopMapItemView(
                s.id(),
                s.shopName(),
                s.notice(),
                s.status(),
                s.shopAddress(),
                s.imageUrl(),
                point.lng(),
                point.lat(),
                point.exact(),
                meters,
                km,
                eta
        );
    }

    private LocationPointView resolveShopPoint(long shopId, String name, String address, BigDecimal lng, BigDecimal lat) {
        boolean exact = lng != null && lat != null;
        Coord coord = exact ? new Coord(lng, lat) : GeoMath.defaultShopCoord(shopId);
        return new LocationPointView(name, address, coord.lng(), coord.lat(), exact);
    }

    private LocationPointView resolveOrderShopPoint(OrderMapContext ctx) {
        if (ctx.shopLng() != null && ctx.shopLat() != null) {
            return new LocationPointView(ctx.shopName(), ctx.shopAddress(), ctx.shopLng(), ctx.shopLat(), true);
        }
        if (ctx.currentShopLng() != null && ctx.currentShopLat() != null) {
            return new LocationPointView(ctx.shopName(), ctx.shopAddress(), ctx.currentShopLng(), ctx.currentShopLat(), true);
        }
        Coord def = GeoMath.defaultShopCoord(ctx.shopId());
        return new LocationPointView(ctx.shopName(), ctx.shopAddress(), def.lng(), def.lat(), false);
    }

    private LocationPointView resolveOrderDeliveryPoint(OrderMapContext ctx) {
        if (ctx.deliveryLng() != null && ctx.deliveryLat() != null) {
            return new LocationPointView("收货地址", ctx.deliveryAddress(), ctx.deliveryLng(), ctx.deliveryLat(), true);
        }
        if (ctx.userLng() != null && ctx.userLat() != null) {
            return new LocationPointView("收货地址", ctx.deliveryAddress(), ctx.userLng(), ctx.userLat(), true);
        }
        Coord def = GeoMath.defaultDeliveryCoord(ctx.userId() != null ? ctx.userId() : ctx.id());
        return new LocationPointView("收货地址", ctx.deliveryAddress(), def.lng(), def.lat(), false);
    }

    private BigDecimal normalizeNonNegative(BigDecimal value, BigDecimal defaultVal) {
        if (value == null) {
            return defaultVal;
        }
        if (value.compareTo(BigDecimal.ZERO) < 0) {
            throw BusinessException.validation("数值不能为负数");
        }
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    private BigDecimal normalizeHeading(BigDecimal value) {
        if (value == null) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        double deg = value.doubleValue();
        if (!Double.isFinite(deg)) {
            throw BusinessException.validation("航向角无效");
        }
        double norm = ((deg % 360.0) + 360.0) % 360.0;
        return BigDecimal.valueOf(norm).setScale(2, RoundingMode.HALF_UP);
    }

    private BusinessException forbidden(String message) {
        return new BusinessException(HttpStatus.FORBIDDEN, "FORBIDDEN", message);
    }
}

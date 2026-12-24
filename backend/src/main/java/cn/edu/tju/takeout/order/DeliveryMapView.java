package cn.edu.tju.takeout.order;

import java.time.Instant;
import java.util.List;

/**
 * 订单配送地图视图（示意地图）。
 *
 * <p>坐标使用 800×560 的示意地图空间（非真实经纬度），由服务端按地址稳定推演，
 * 同一订单每次查询得到相同坐标与路线。门店与收货点的地址文本不在此响应中重复下发，
 * 由订单/店铺接口按角色权限提供。
 */
public record DeliveryMapView(
        long orderId,
        String orderNo,
        String status,
        String paymentStatus,
        Store store,
        Point destination,
        List<Point> route,
        Rider rider,
        Integer etaMinutes,
        Instant generatedAt) {

    public record Store(long shopId, String name, String address, int x, int y) {}

    public record Point(int x, int y) {}

    /** 骑手位置：仅 DELIVERING / DELIVERED / COMPLETED 时有值。 */
    public record Rider(int x, int y, double progress) {}
}

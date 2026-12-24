package cn.edu.tju.takeout.map;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public final class MapDtos {
    private MapDtos() {}

    public record LocationUpdateRequest(
            BigDecimal lng,
            BigDecimal lat,
            String address
    ) {}

    public record RiderLocationRequest(
            Long orderId,
            BigDecimal lng,
            BigDecimal lat,
            BigDecimal speed,
            BigDecimal heading,
            BigDecimal accuracy
    ) {}

    public record SimulateMoveRequest(
            Integer progressPercent
    ) {}

    public record LocationPointView(
            String label,
            String address,
            BigDecimal lng,
            BigDecimal lat,
            boolean exact
    ) {}

    public record ShopMapItemView(
            Long id,
            String shopName,
            String notice,
            String status,
            String shopAddress,
            String imageUrl,
            BigDecimal lng,
            BigDecimal lat,
            boolean exact,
            Integer distanceMeters,
            BigDecimal distanceKm,
            Integer estimatedMinutes
    ) {}

    public record RiderBriefView(
            Long id,
            String name,
            String phoneMasked
    ) {}

    public record RiderPointView(
            Long riderId,
            Long orderId,
            BigDecimal lng,
            BigDecimal lat,
            BigDecimal speed,
            BigDecimal heading,
            BigDecimal accuracy,
            Instant updatedAt
    ) {}

    public record TrackPointView(
            BigDecimal lng,
            BigDecimal lat,
            Instant recordedAt
    ) {}

    public record OrderTrackingView(
            Long orderId,
            String orderNo,
            String status,
            boolean trackingActive,
            LocationPointView shop,
            LocationPointView delivery,
            RiderBriefView rider,
            RiderPointView riderLocation,
            Integer distanceToDestinationMeters,
            Integer estimatedMinutes,
            List<TrackPointView> track
    ) {}
}

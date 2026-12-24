package cn.edu.tju.takeout.map;

import cn.edu.tju.takeout.auth.UserPrincipal;
import cn.edu.tju.takeout.common.ApiResponse;
import cn.edu.tju.takeout.map.MapDtos.LocationPointView;
import cn.edu.tju.takeout.map.MapDtos.LocationUpdateRequest;
import cn.edu.tju.takeout.map.MapDtos.OrderTrackingView;
import cn.edu.tju.takeout.map.MapDtos.RiderLocationRequest;
import cn.edu.tju.takeout.map.MapDtos.RiderPointView;
import cn.edu.tju.takeout.map.MapDtos.ShopMapItemView;
import cn.edu.tju.takeout.map.MapDtos.SimulateMoveRequest;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping("/api/v2/map")
public class MapController {
    private final MapService mapService;

    public MapController(MapService mapService) {
        this.mapService = mapService;
    }

    @GetMapping("/shops")
    public ApiResponse<List<ShopMapItemView>> nearbyShops(
            @RequestParam(required = false) BigDecimal lng,
            @RequestParam(required = false) BigDecimal lat,
            @RequestParam(required = false) Double radiusKm,
            @RequestParam(required = false) String keyword) {
        return ApiResponse.success(mapService.listNearbyShops(lng, lat, radiusKm, keyword));
    }

    @GetMapping("/shops/{shopId}")
    public ApiResponse<LocationPointView> shopLocation(@PathVariable long shopId) {
        return ApiResponse.success(mapService.getShopLocation(shopId));
    }

    @GetMapping("/merchant/shop")
    public ApiResponse<LocationPointView> merchantShopLocation(@AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.success(mapService.getMerchantShopLocation(principal.userId()));
    }

    @PutMapping("/merchant/shop")
    public ApiResponse<LocationPointView> updateMerchantShopLocation(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestBody LocationUpdateRequest request) {
        return ApiResponse.success(mapService.updateMerchantShopLocation(principal.userId(), request));
    }

    @GetMapping("/users/me")
    public ApiResponse<LocationPointView> myLocation(@AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.success(mapService.getUserLocation(principal.userId()));
    }

    @PutMapping("/users/me")
    public ApiResponse<LocationPointView> updateMyLocation(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestBody LocationUpdateRequest request) {
        return ApiResponse.success(mapService.updateUserLocation(principal.userId(), request));
    }

    @PostMapping("/rider/location")
    public ApiResponse<RiderPointView> reportRiderLocation(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestBody RiderLocationRequest request) {
        return ApiResponse.success(mapService.reportRiderLocation(principal.userId(), request));
    }

    @PostMapping("/rider/orders/{orderId}/simulate")
    public ApiResponse<OrderTrackingView> simulateRiderMove(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable long orderId,
            @RequestBody(required = false) SimulateMoveRequest request) {
        Integer pct = request == null ? null : request.progressPercent();
        return ApiResponse.success(mapService.simulateRiderMove(principal.userId(), orderId, pct));
    }

    @GetMapping("/orders/{orderId}/tracking")
    public ApiResponse<OrderTrackingView> orderTracking(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable long orderId) {
        return ApiResponse.success(mapService.getOrderTracking(orderId, principal));
    }

    @GetMapping(value = "/orders/{orderId}/tracking/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter streamOrderTracking(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable long orderId) {
        return mapService.subscribeOrderTracking(orderId, principal);
    }
}

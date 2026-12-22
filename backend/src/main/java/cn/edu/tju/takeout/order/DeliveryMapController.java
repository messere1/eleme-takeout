package cn.edu.tju.takeout.order;

import cn.edu.tju.takeout.auth.UserPrincipal;
import cn.edu.tju.takeout.common.ApiResponse;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v2/orders")
public class DeliveryMapController {
    private final DeliveryMapService service;

    DeliveryMapController(DeliveryMapService service) {
        this.service = service;
    }

    @GetMapping("/{orderId}/map")
    public ApiResponse<DeliveryMapView> map(
            @AuthenticationPrincipal UserPrincipal actor, @PathVariable long orderId) {
        return ApiResponse.success(service.view(actor, orderId));
    }
}

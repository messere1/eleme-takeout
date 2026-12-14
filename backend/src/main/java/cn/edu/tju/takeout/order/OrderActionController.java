package cn.edu.tju.takeout.order;

import cn.edu.tju.takeout.auth.UserPrincipal;
import cn.edu.tju.takeout.common.ApiResponse;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/orders")
public class OrderActionController {
    private final OrderService orderService;

    public OrderActionController(OrderService orderService) {
        this.orderService = orderService;
    }

    @PostMapping("/{orderId}/cancel")
    public ApiResponse<OrderView> cancel(
            @AuthenticationPrincipal UserPrincipal principal, @PathVariable Long orderId) {
        return ApiResponse.success(orderService.cancel(principal.userId(), orderId));
    }

    @PostMapping("/{orderId}/accept")
    public ApiResponse<OrderView> accept(
            @AuthenticationPrincipal UserPrincipal principal, @PathVariable Long orderId) {
        return ApiResponse.success(orderService.accept(principal.userId(), orderId));
    }

    @PostMapping("/{orderId}/confirm")
    public ApiResponse<OrderView> confirm(
            @AuthenticationPrincipal UserPrincipal principal, @PathVariable Long orderId) {
        return ApiResponse.success(orderService.confirmReceived(principal.userId(), orderId));
    }

    @PostMapping("/{orderId}/pay")
    public ApiResponse<OrderView> pay(
            @AuthenticationPrincipal UserPrincipal principal, @PathVariable Long orderId) {
        return ApiResponse.success(orderService.pay(principal.userId(), orderId));
    }
}

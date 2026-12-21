package cn.edu.tju.takeout.rider;

import cn.edu.tju.takeout.auth.UserPrincipal;
import cn.edu.tju.takeout.common.ApiResponse;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/rider/orders")
public class RiderController {
    private final RiderService service;

    public RiderController(RiderService service) {
        this.service = service;
    }

    @GetMapping("/available")
    public ApiResponse<List<RiderOrderView>> available() {
        return ApiResponse.success(service.available());
    }

    @GetMapping
    public ApiResponse<List<RiderOrderView>> mine(@AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.success(service.mine(principal.userId()));
    }

    @PostMapping("/{id}/claim")
    public ApiResponse<RiderOrderView> claim(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long id) {
        return ApiResponse.success(service.claim(principal.userId(), id));
    }

    @PostMapping("/{id}/deliver")
    public ApiResponse<RiderOrderView> deliver(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long id) {
        return ApiResponse.success(service.deliver(principal.userId(), id));
    }
}

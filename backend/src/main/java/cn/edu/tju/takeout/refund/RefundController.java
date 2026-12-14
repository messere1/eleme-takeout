package cn.edu.tju.takeout.refund;

import cn.edu.tju.takeout.auth.UserPrincipal;
import cn.edu.tju.takeout.common.ApiResponse;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class RefundController {
    private final RefundService service;

    public RefundController(RefundService service) {
        this.service = service;
    }

    @PostMapping("/orders/{orderId}/refunds")
    public ApiResponse<RefundRequest> create(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long orderId,
            @Valid @RequestBody CreateRefundRequest body) {
        return ApiResponse.success(service.create(principal.userId(), orderId, body));
    }

    @GetMapping("/refunds")
    public ApiResponse<List<RefundRequest>> mine(
            @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.success(service.mine(principal.userId()));
    }
}

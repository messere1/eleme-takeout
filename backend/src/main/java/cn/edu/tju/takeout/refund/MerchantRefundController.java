package cn.edu.tju.takeout.refund;

import cn.edu.tju.takeout.auth.UserPrincipal;
import cn.edu.tju.takeout.common.ApiResponse;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class MerchantRefundController {
    private final RefundService service;

    public MerchantRefundController(RefundService service) {
        this.service = service;
    }

    @GetMapping("/merchant/refunds")
    public ApiResponse<List<RefundRequest>> merchant(
            @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.success(service.merchant(principal.userId()));
    }

    @PatchMapping("/merchant/refunds/{id}")
    public ApiResponse<RefundRequest> merchantDecide(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long id,
            @Valid @RequestBody RefundDecisionRequest body) {
        return ApiResponse.success(service.merchantDecide(principal.userId(), id, body.status()));
    }
}

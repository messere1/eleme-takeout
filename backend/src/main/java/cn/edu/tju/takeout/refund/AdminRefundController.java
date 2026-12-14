package cn.edu.tju.takeout.refund;

import cn.edu.tju.takeout.auth.UserPrincipal;
import cn.edu.tju.takeout.common.ApiResponse;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class AdminRefundController {
    private final RefundService service;

    public AdminRefundController(RefundService service) {
        this.service = service;
    }

    @GetMapping("/admin/refunds")
    public ApiResponse<Map<String, Object>> all(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.success(service.all(page, size));
    }

    @PatchMapping("/admin/refunds/{id}")
    public ApiResponse<RefundRequest> decide(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long id,
            @Valid @RequestBody RefundDecisionRequest body) {
        return ApiResponse.success(service.decide(principal.userId(), id, body.status()));
    }
}

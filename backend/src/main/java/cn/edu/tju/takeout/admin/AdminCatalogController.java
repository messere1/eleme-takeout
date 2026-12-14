package cn.edu.tju.takeout.admin;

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
@RequestMapping("/api/v1/admin")
public class AdminCatalogController {
    private final AdminService service;

    public AdminCatalogController(AdminService service) {
        this.service = service;
    }

    @GetMapping("/merchants")
    public ApiResponse<Map<String, Object>> merchants(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.success(service.merchants(page, size));
    }

    @GetMapping("/products")
    public ApiResponse<Map<String, Object>> products(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.success(service.products(page, size));
    }

    @PatchMapping("/merchants/{id}/status")
    public ApiResponse<Void> merchantStatus(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long id,
            @Valid @RequestBody AdminStatusRequest request) {
        service.merchantStatus(principal.userId(), id, request.status());
        return ApiResponse.success(null);
    }

    @PatchMapping("/products/{id}/status")
    public ApiResponse<Void> productStatus(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long id,
            @Valid @RequestBody AdminStatusRequest request) {
        service.productStatus(principal.userId(), id, request.status());
        return ApiResponse.success(null);
    }
}

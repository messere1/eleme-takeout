package cn.edu.tju.takeout.catalog;

import cn.edu.tju.takeout.auth.UserPrincipal;
import cn.edu.tju.takeout.common.ApiResponse;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/merchant/shop/business-categories")
public class MerchantBusinessCategoryController {
    private final BusinessCategoryService service;

    public MerchantBusinessCategoryController(BusinessCategoryService service) {
        this.service = service;
    }

    @GetMapping
    public ApiResponse<List<BusinessCategory>> categories(@AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.success(service.forMerchant(principal.userId()));
    }

    @PutMapping
    public ApiResponse<List<BusinessCategory>> updateCategories(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody ShopBusinessCategoriesRequest request) {
        return ApiResponse.success(service.replace(principal.userId(), request.categoryIds()));
    }
}

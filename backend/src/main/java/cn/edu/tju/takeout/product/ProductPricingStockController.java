package cn.edu.tju.takeout.product;

import cn.edu.tju.takeout.auth.UserPrincipal;
import cn.edu.tju.takeout.common.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class ProductPricingStockController {
    private final ProductPricingStockService productService;

    public ProductPricingStockController(ProductPricingStockService productService) {
        this.productService = productService;
    }

    @PatchMapping("/products/{productId}/stock")
    public ApiResponse<ProductView> updateStock(
            @AuthenticationPrincipal UserPrincipal principal, @PathVariable Long productId,
            @Valid @RequestBody StockRequest request) {
        return ApiResponse.success(
                productService.updateStock(principal.userId(), productId, request));
    }

    @PatchMapping("/products/{productId}/price")
    public ApiResponse<ProductView> updatePrice(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long productId,
            @Valid @RequestBody ProductPriceRequest request) {
        return ApiResponse.success(
                productService.updatePrice(principal.userId(), productId, request));
    }
}

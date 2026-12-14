package cn.edu.tju.takeout.product;

import cn.edu.tju.takeout.common.ApiResponse;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class ProductController {
    private final ProductService productService;

    public ProductController(ProductService productService) {
        this.productService = productService;
    }

    @GetMapping("/shops/{shopId}/products")
    public ApiResponse<List<ProductView>> list(
            @PathVariable Long shopId, @RequestParam Long categoryId) {
        return ApiResponse.success(productService.listVisible(shopId, categoryId));
    }

    @GetMapping("/categories/{categoryId}/products")
    public ApiResponse<ProductPage> list(
            @PathVariable Long categoryId,
            @RequestParam(defaultValue = "1") Integer page,
            @RequestParam(defaultValue = "20") Integer size) {
        return ApiResponse.success(productService.listVisible(categoryId, page, size));
    }

    @GetMapping("/products/{productId}")
    public ApiResponse<ProductView> getProduct(@PathVariable Long productId) {
        return ApiResponse.success(productService.getVisibleProduct(productId));
    }
}

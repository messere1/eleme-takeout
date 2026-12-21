package cn.edu.tju.takeout.product;

import cn.edu.tju.takeout.common.BusinessException;
import org.springframework.stereotype.Service;

@Service
public class ProductPricingStockService {
    private final ProductMapper products;
    private final ProductAccess access;

    public ProductPricingStockService(ProductMapper products, ProductAccess access) {
        this.products = products;
        this.access = access;
    }

    @org.springframework.transaction.annotation.Transactional
    public ProductView updatePrice(Long merchantId, Long productId, ProductPriceRequest request) {
        Product product = access.requireProduct(merchantId, productId, "无权修改该商品");
        if (products.requiresMallRepricing(productId, request.price()))
            throw new BusinessException(org.springframework.http.HttpStatus.CONFLICT,"MALL_PRICE_REQUIRED",
                    "请同步设置积分商城价格");
        product.updatePrice(request.price());
        products.updatePrice(product);
        return ProductView.from(product);
    }

    public ProductView updateStock(Long merchantId, Long productId, StockRequest request) {
        if (request.stock() == null || request.stock() < 0) {
            throw BusinessException.validation("库存不能小于0");
        }
        Product product = access.requireProduct(merchantId, productId, "无权操作该店铺");
        product.updateStock(request.stock());
        products.updateStock(product);
        return ProductView.from(product);
    }

    public void decreaseStock(Long productId, Integer quantity) {
        if (quantity == null || quantity <= 0) {
            throw BusinessException.validation("扣减数量必须大于0");
        }
        if (products.decreaseStockIfAvailable(productId, quantity) <= 0) {
            throw BusinessException.conflict("商品库存不足");
        }
    }
}

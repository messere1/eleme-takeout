package cn.edu.tju.takeout.product;

import cn.edu.tju.takeout.common.BusinessException;
import cn.edu.tju.takeout.shop.Shop;
import cn.edu.tju.takeout.shop.ShopMapper;
import org.springframework.stereotype.Component;

@Component
public class ProductAccess {
    private final ProductMapper products;
    private final ShopMapper shops;

    public ProductAccess(ProductMapper products, ShopMapper shops) {
        this.products = products;
        this.shops = shops;
    }

    void requireShop(Long merchantId, Long shopId, String denialMessage) {
        Shop shop = shops.findById(shopId).orElseThrow(() -> BusinessException.notFound("店铺不存在"));
        if (!shop.getMerchantId().equals(merchantId)) {
            throw BusinessException.forbidden(denialMessage);
        }
    }

    Product requireProduct(Long merchantId, Long productId, String denialMessage) {
        Product product = products.findById(productId)
                .orElseThrow(() -> BusinessException.notFound("商品不存在"));
        requireShop(merchantId, product.getShopId(), denialMessage);
        return product;
    }

    Long shopId(Long merchantId) {
        return shops.findByMerchantId(merchantId)
                .orElseThrow(() -> BusinessException.notFound("当前商家尚未创建店铺")).getId();
    }
}

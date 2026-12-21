package cn.edu.tju.takeout.catalog;

import cn.edu.tju.takeout.common.BusinessException;
import cn.edu.tju.takeout.shop.ShopMapper;
import java.util.List;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BusinessCategoryService {
    public static final int MAX_CATEGORIES = 3;

    private final BusinessCategoryMapper categories;
    private final ShopMapper shops;

    public BusinessCategoryService(BusinessCategoryMapper categories, ShopMapper shops) {
        this.categories = categories;
        this.shops = shops;
    }

    public List<BusinessCategory> enabled() {
        return categories.findEnabled();
    }

    public List<BusinessCategory> forMerchant(Long merchantId) {
        return categories.findByShopId(shopId(merchantId));
    }

    @Transactional
    public List<BusinessCategory> replace(Long merchantId, List<Long> requestedIds) {
        Long shopId = shopId(merchantId);
        List<Long> ids = requestedIds.stream().filter(Objects::nonNull).distinct().toList();
        if (ids.isEmpty() || ids.size() > MAX_CATEGORIES) {
            throw BusinessException.validation("请选择一至三个经营品类");
        }
        if (ids.stream().anyMatch(id -> categories.countEnabledById(id) == 0)) {
            throw BusinessException.validation("经营品类不存在或已停用");
        }
        categories.deleteByShopId(shopId);
        ids.forEach(id -> categories.linkShop(shopId, id));
        return categories.findByShopId(shopId);
    }

    private Long shopId(Long merchantId) {
        return shops.findByMerchantId(merchantId)
                .orElseThrow(() -> BusinessException.notFound("店铺不存在")).getId();
    }
}

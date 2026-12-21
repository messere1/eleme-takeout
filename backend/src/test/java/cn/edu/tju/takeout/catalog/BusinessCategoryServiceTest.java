package cn.edu.tju.takeout.catalog;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import cn.edu.tju.takeout.common.BusinessException;
import cn.edu.tju.takeout.shop.Shop;
import cn.edu.tju.takeout.shop.ShopMapper;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class BusinessCategoryServiceTest {
    private final ShopMapper shops = mock(ShopMapper.class);
    private final BusinessCategoryMapper categories = mock(BusinessCategoryMapper.class);
    private final BusinessCategoryService service = new BusinessCategoryService(categories, shops);

    @BeforeEach
    void setUp() {
        Shop shop = Shop.initiallyClosed(1L, "测试店铺");
        shop.setId(10L);
        when(shops.findByMerchantId(1L)).thenReturn(Optional.of(shop));
        when(categories.countEnabledById(2L)).thenReturn(1);
    }

    @Test
    void validatesAllIdsBeforeRemovingExistingLinks() {
        assertThatThrownBy(() -> service.replace(1L, List.of(2L, 3L)))
                .isInstanceOf(BusinessException.class);
        verify(categories, never()).deleteByShopId(10L);
    }

    @Test
    void linksEachCategoryOnlyOnce() {
        service.replace(1L, List.of(2L, 2L));
        verify(categories).deleteByShopId(10L);
        verify(categories).linkShop(10L, 2L);
    }
}

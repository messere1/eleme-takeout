package cn.edu.tju.takeout.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import cn.edu.tju.takeout.cart.CartCheckoutLine;
import cn.edu.tju.takeout.common.BusinessException;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class CheckoutSelectionTest {
    private final List<CartCheckoutLine> cart = List.of(
            CartCheckoutLine.of(1L, 10L, 1L, "茶", new BigDecimal("1.125"), 2, 3, "ON_SALE"),
            CartCheckoutLine.of(2L, 20L, 2L, "水", BigDecimal.ONE, 1, 3, "OFF_SALE"));

    @Test
    void selectsOnlyRequestedShopAndRoundsAfterMultiplication() {
        CheckoutSelection selection = CheckoutSelection.select(cart, 10L);
        assertThat(selection.lines()).containsExactly(cart.get(0));
        assertThat(selection.totalAmount()).isEqualTo(new BigDecimal("2.25"));
    }

    @Test
    void rejectsMixedShopsWithoutAnExplicitSelection() {
        assertThatThrownBy(() -> CheckoutSelection.select(cart, null))
                .isInstanceOf(BusinessException.class).hasMessage("一次订单只能包含同一家店铺的商品");
    }

    @Test
    void rejectsUnavailableProductsInSelectedShop() {
        CheckoutSelection selection = CheckoutSelection.select(cart, 20L);
        assertThatThrownBy(selection::totalAmount)
                .isInstanceOf(BusinessException.class).hasMessage("购物车中存在已下架商品");
    }
}

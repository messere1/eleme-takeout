package cn.edu.tju.takeout.order;

import cn.edu.tju.takeout.cart.CartCheckoutLine;
import cn.edu.tju.takeout.common.BusinessException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import org.springframework.http.HttpStatus;

/** 一次结算只允许一家店铺。未指定店铺的旧入口不允许混合结算。 */
final class CheckoutSelection {
    private final Long shopId;
    private final List<CartCheckoutLine> lines;

    private CheckoutSelection(Long shopId, List<CartCheckoutLine> lines) {
        this.shopId = shopId;
        this.lines = List.copyOf(lines);
    }

    static CheckoutSelection select(List<CartCheckoutLine> cart, Long requestedShopId) {
        if (cart.isEmpty()) {
            throw conflict("购物车为空");
        }
        if (requestedShopId != null) {
            List<CartCheckoutLine> selected = cart.stream()
                    .filter(line -> requestedShopId.equals(line.getShopId()))
                    .toList();
            if (selected.isEmpty()) {
                throw conflict("所选店铺购物车为空");
            }
            return new CheckoutSelection(requestedShopId, selected);
        }
        Long shopId = cart.get(0).getShopId();
        if (cart.stream().anyMatch(line -> !shopId.equals(line.getShopId()))) {
            throw conflict("一次订单只能包含同一家店铺的商品");
        }
        return new CheckoutSelection(shopId, cart);
    }

    Long shopId() {
        return shopId;
    }

    List<CartCheckoutLine> lines() {
        return lines;
    }

    BigDecimal totalAmount() {
        BigDecimal total = BigDecimal.ZERO;
        for (CartCheckoutLine line : lines) {
            if (!"ON_SALE".equals(line.getStatus())) {
                throw conflict("购物车中存在已下架商品");
            }
            total = total.add(line.getPrice().multiply(BigDecimal.valueOf(line.getQuantity())));
        }
        return total.setScale(2, RoundingMode.HALF_UP);
    }

    private static BusinessException conflict(String message) {
        return new BusinessException(HttpStatus.CONFLICT, "BUSINESS_CONFLICT", message);
    }
}

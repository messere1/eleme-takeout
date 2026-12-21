package cn.edu.tju.takeout.order;

import cn.edu.tju.takeout.wallet.RedemptionSettlement;
import cn.edu.tju.takeout.common.BusinessException;
import cn.edu.tju.takeout.shop.ShopMapper;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RedemptionOrderService {
    private final OrderMapper orders;
    private final RedemptionSettlement settlement;
    private final Clock clock;

    private final ShopMapper shops;

    RedemptionOrderService(OrderMapper orders, RedemptionSettlement settlement, Clock clock, ShopMapper shops) {
        this.shops = shops;
        this.orders = orders;
        this.settlement = settlement;
        this.clock = clock;
    }

    public record Receipt(long orderId, long spendId) {}
    public record Delivery(String recipientName, String recipientPhone, String deliveryAddress) {}

    @Transactional(propagation = Propagation.MANDATORY)
    public void lockWallets(long user,long merchant) {
        settlement.lockWallets(user,merchant);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public Receipt create(long user, long merchant, long shop, long product, String name,
                          long unitPoints, int quantity, long fee, Delivery delivery) {
        long total = Math.multiplyExact(unitPoints, quantity);
        var now = LocalDateTime.now(clock);
        var shopInfo = shops.findById(shop).orElseThrow(() -> BusinessException.notFound("店铺不存在"));
        if (!"OPEN".equals(shopInfo.getStatus()) || !shopInfo.isOpenAt(now.toLocalTime()))
            throw BusinessException.conflict("当前不在店铺营业时间内");
        if (orders.lockCheckoutWalletStatuses(user, merchant).contains("CLOSED")
                || orders.suspendedForDebt(merchant, clock.instant()) > 0)
            throw BusinessException.conflict("钱包已注销或商家暂停接单");
        String no = "PX" + UUID.randomUUID().toString().replace("-", "").substring(0, 30);
        var order = Order.created(no, user, shop, BigDecimal.valueOf(total+fee, 2), now);
        order.setSettlementMode("WALLET");
        order.setRecipient(delivery.recipientName(), delivery.recipientPhone(), delivery.deliveryAddress());
        order.markPaid(now);
        orders.insert(order);
        orders.insertItem(OrderItem.restore(null, order.getId(), product, name, BigDecimal.valueOf(unitPoints, 2),
                quantity, BigDecimal.valueOf(total,2)));
        return new Receipt(order.getId(), settlement.freeze(user, merchant, order.getId(), total, fee));
    }
}

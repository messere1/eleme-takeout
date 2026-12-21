package cn.edu.tju.takeout.wallet;

import static cn.edu.tju.takeout.wallet.WalletData.*;
import cn.edu.tju.takeout.common.BusinessException;
import cn.edu.tju.takeout.order.Order;
import cn.edu.tju.takeout.order.OrderMapper;
import cn.edu.tju.takeout.points.PointRewardService;
import cn.edu.tju.takeout.points.PointService;
import com.fasterxml.jackson.databind.JsonNode;
import java.time.*;
import java.util.Map;
import org.springframework.stereotype.Service;

/** 写操作由 WalletCommands 在同一事务中执行，先锁订单，再按 ID 锁钱包，最后锁积分。 */
@Service
class CheckoutService {
    private final OrderMapper orders;
    private final PointService points;
    private final PointRewardService rewards;
    private final WalletStore store;
    private final WalletCredit credit;

    CheckoutService(OrderMapper orders,PointService points,PointRewardService rewards,WalletStore store,WalletCredit credit) {
        this.orders=orders;
        this.points=points;
        this.rewards=rewards;
        this.store=store;
        this.credit=credit;
    }

    Order order(long user,long orderId) {
        if (orderId<1) throw invalid("orderId");
        var order=orders.findByIdForUpdate(orderId).orElseThrow(()->BusinessException.notFound("订单不存在"));
        if (order.getUserId()!=user) throw BusinessException.forbidden("无权操作该订单");
        if (!"WALLET".equals(order.getSettlementMode())) throw BusinessException.conflict("旧订单请使用原结算接口");
        return order;
    }

    private Instant deadline(Order order) {
        if (!"CREATED".equals(order.getStatus()) || !"UNPAID".equals(order.getPaymentStatus())
                || order.getPaymentDeadline()==null || !order.getPaymentDeadline().isAfter(LocalDateTime.now(store.clock)))
            throw BusinessException.conflict("订单已超时或不可支付");
        return order.getPaymentDeadline().atZone(store.clock.getZone()).toInstant();
    }

    Object quote(long user,long orderId,JsonNode body) {
        long count=integer(body,"pointsToUse",0,Long.MAX_VALUE);
        Order order=order(user,orderId);
        Instant end=deadline(order), limit=store.clock.instant().plusSeconds(300);
        if (end.isAfter(limit)) end=limit;
        var discount=points.previewDiscount(user,order.getTotalAmount(),count);
        long amount=cents(order.getTotalAmount()), off=cents(discount.pointsDiscount());
        String quote=id();
        store.db.update("""
                INSERT INTO wallet_quotes(id,order_id,original,points,discount,rule_id,rule_version,expires_at)
                VALUES(?,?,?,?,?,?,?,?)
                """,quote,orderId,amount,count,off,discount.ruleId(),discount.ruleVersion(),timestamp(end));
        return fields("quoteId",quote,"orderId",orderId,"orderAmount",money(amount),"pointsToUse",count,
                "pointsDiscount",money(off),"payableAmount",money(amount-off),
                "bonusLimit",money(VirtualWallet.bonusLimit(amount-off)),"ruleVersion",discount.ruleVersion(),"expiresAt",end);
    }

    Object pay(long user,long orderId,JsonNode body) {
        if (!"WALLET".equals(text(body,"method",20))) throw invalid("method");
        String quote=text(body,"quoteId",64);
        Order order=order(user,orderId);
        deadline(order);
        var q=store.one("SELECT * FROM wallet_quotes WHERE id=?",quote);
        long merchant=number(store.one("SELECT merchant_id FROM shops WHERE id=?",order.getShopId()),"merchant_id");
        var wallets = store.lockOrderWallets(user, merchant);
        var buyer = wallets.customer();
        var seller = wallets.merchant();
        seller.requireActive();
        long amount=cents(order.getTotalAmount()), off=number(q,"discount"), paid=amount-off;
        Instant expiresAt = instant(q,"expires_at");
        if (number(q,"order_id")!=orderId || amount!=number(q,"original") ||
                expiresAt == null || !store.clock.instant().isBefore(expiresAt))
            throw conflict("QUOTE_EXPIRED","报价已过期或不匹配，请重新报价");
        var split=buyer.purchase(paid);
        seller.freeze(paid);
        credit.borrow(buyer,orderId,split.credit());
        var discount=new PointService.Discount(number(q,"points"),yuan(off),number(q,"rule_id"),(int)number(q,"rule_version"));
        long pointsEntry=points.spend(user,"pay:"+orderId,order.getTotalAmount(),discount);
        Instant now=store.clock.instant();
        if (!now.isBefore(expiresAt)) throw conflict("QUOTE_EXPIRED","报价已过期");
        if (orders.markPaid(orderId,user,LocalDateTime.ofInstant(now,store.clock.getZone()))!=1)
            throw BusinessException.conflict("订单状态已变化");
        store.save(buyer);
        store.save(seller);
        String tx=store.record("ORDER_PAYMENT",paid,buyer.id,seller.id,""+orderId,null);
        store.db.update("""
                INSERT INTO wallet_payments(order_id,tx_id,merchant_id,paid,principal,bonus,credit,quote_id,points_entry,bonus_group)
                VALUES(?,?,?,?,?,?,?,?,?,?)
                """,orderId,tx,merchant,paid,split.cash(),split.reward(),split.credit(),quote,pointsEntry,store.pool.current(buyer.id));
        store.postPrincipal(buyer.id,tx,-split.cash());
        store.spendBonus(buyer.id,orderId,split.reward());
        return fields("paymentId",tx,"orderId",orderId,"orderStatus","CREATED","paymentStatus","PAID",
                "orderAmount",money(amount),"pointsUsed",discount.pointsToUse(),"pointsDiscount",money(off),
                "paidAmount",money(paid),"walletTransactionId",tx,"paidAt",now);
    }

    Map<String,Object> payment(long order) {
        return store.db.queryForList("SELECT * FROM wallet_payments WHERE order_id=?",order)
                .stream().findFirst().orElseThrow(()->new IllegalStateException("缺少支付快照"));
    }

    Object confirm(long user,long orderId) {
        Order order=order(user,orderId);
        if (!"DELIVERED".equals(order.getStatus()) || !"PAID".equals(order.getPaymentStatus()))
            throw BusinessException.conflict("订单不可确认收货");
        var p=payment(orderId);
        var seller=store.lock(store.owner("MERCHANT",number(p,"merchant_id")));
        long paid=number(p,"paid"), release=paid-number(p,"refunded");
        seller.unfreeze(release);
        seller.credit(release,0);
        store.save(seller);
        if (orders.transitionStatus(orderId,"DELIVERED","COMPLETED")!=1) throw BusinessException.conflict("订单状态已变化");
        store.db.update("UPDATE wallet_payments SET released=? WHERE order_id=?",release,orderId);
        String tx=store.record("SETTLEMENT_RELEASE",release,seller.id,seller.id,""+orderId,(String)p.get("tx_id"));
        store.postPrincipal(seller.id,tx,release);
        if (Boolean.TRUE.equals(store.db.queryForObject("SELECT EXISTS(SELECT 1 FROM point_redemptions WHERE order_id=?)",
                Boolean.class, orderId))) {
            return fields("orderId",orderId,"status","COMPLETED","settlementTransactionId",tx);
        }
        long event=rewards.append(user,orderId,yuan(paid),store.clock.instant());
        return fields("orderId",orderId,"status","COMPLETED","settlementTransactionId",tx,"pointsEventId",""+event);
    }
}

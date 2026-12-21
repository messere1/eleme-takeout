package cn.edu.tju.takeout.wallet;

import cn.edu.tju.takeout.common.BusinessException;
import cn.edu.tju.takeout.points.PointService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RedemptionSettlement {
    private final WalletStore store;
    private final PointService points;

    private final WalletService wallets;

    RedemptionSettlement(WalletStore store, PointService points, WalletService wallets) {
        this.wallets = wallets;
        this.store = store;
        this.points = points;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void lockWallets(long customer,long merchant) {
        // 先锁钱包再锁商品，与普通订单保持一致。商品由平台结算，配送费由顾客本金支付。
        wallets.open("CUSTOMER", customer);
        wallets.open("MERCHANT", merchant);
        try {
            store.lockOrderWallets(customer,merchant);
        } catch (BusinessException ex) {
            if (!"RESOURCE_NOT_FOUND".equals(ex.code())) throw ex;
            throw BusinessException.conflict("钱包已注销或商家暂停接单");
        }
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public long freeze(long customer,long merchant,long order,long units,long fee) {
        var pair = store.lockOrderWallets(customer, merchant);
        pair.customer().requireActive();
        var seller = pair.merchant();
        seller.requireActive();
        long entry = points.redeemProduct(customer, order, units);
        if (fee>0) {
            pair.customer().debit(fee,0);
            store.save(pair.customer());
            String charge=store.record("DELIVERY_FEE",fee,pair.customer().id,seller.id,""+order,null);
            store.postPrincipal(pair.customer().id,charge,-fee);
        }
        seller.freeze(units+fee);
        store.save(seller);
        String tx = store.record("ORDER_PAYMENT", units, "PLATFORM", seller.id, Long.toString(order), null);
        store.db.update("""
                INSERT INTO wallet_payments(order_id,tx_id,merchant_id,paid,principal,bonus,credit,points_entry)
                VALUES(?,?,?,?,?,0,0,?)
                """, order, tx, merchant, units+fee, units+fee, entry);
        return entry;
    }
}

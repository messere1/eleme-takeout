package cn.edu.tju.takeout.wallet;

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
    public long freeze(long customer, long merchant, long order, long units) {
        // 一积分等于一分人民币。本金来自平台，不动顾客的本金、赠金和授信。
        wallets.open("CUSTOMER", customer);
        wallets.open("MERCHANT", merchant);
        var pair = store.lockOrderWallets(customer, merchant);
        pair.customer().requireActive();
        var seller = pair.merchant();
        seller.requireActive();
        long entry = points.redeemProduct(customer, order, units);
        seller.freeze(units);
        store.save(seller);
        String tx = store.record("ORDER_PAYMENT", units, "PLATFORM", seller.id, Long.toString(order), null);
        store.db.update("""
                INSERT INTO wallet_payments(order_id,tx_id,merchant_id,paid,principal,bonus,credit,points_entry)
                VALUES(?,?,?,?,?,0,0,?)
                """, order, tx, merchant, units, units, entry);
        return entry;
    }
}

package cn.edu.tju.takeout.wallet;

import static cn.edu.tju.takeout.wallet.WalletData.*;
import java.time.*;
import java.util.Map;

/** 每家商户从注册时刻起按完整 30 天结算，调用方持有钱包锁。 */
final class MerchantRisk {
    private static final Duration CYCLE = Duration.ofDays(30);
    private static final Duration GRACE = Duration.ofDays(15);
    private final WalletStore store;

    MerchantRisk(WalletStore store) { this.store = store; }

    private long limit(String wallet, Instant start) {
        // 统计上期已解冻订单在期末的实收，排除充值、授信和冻结款。
        long income = store.db.queryForObject("""
                SELECT COALESCE(SUM(p.paid-COALESCE((
                    SELECT SUM(r.amount) FROM wallet_refunds r WHERE r.order_id=p.order_id
                    AND r.status='APPROVED' AND r.handled_at<?
                ),0)),0) FROM wallet_transactions t JOIN wallet_payments p ON p.tx_id=t.related_id
                WHERE t.recipient=? AND t.kind='SETTLEMENT_RELEASE' AND t.status='SUCCEEDED'
                AND t.created_at>=? AND t.created_at<?
                """, Long.class,timestamp(start),wallet,timestamp(start.minus(CYCLE)),timestamp(start));
        return Math.multiplyExact(income,4)/5;
    }

    private Instant registeredAt(String wallet) {
        var dates=store.db.queryForList("""
                SELECT m.created_at FROM merchants m JOIN wallets w ON w.owner_id=m.id WHERE w.id=?
                """,LocalDateTime.class,wallet);
        return dates.isEmpty()?store.clock.instant():dates.get(0).atZone(store.clock.getZone()).toInstant();
    }

    long reserve(VirtualWallet wallet) {
        if (!wallet.merchant() || !store.clock.instant().isBefore(registeredAt(wallet.id).plus(CYCLE))) return 0;
        return RefundWindow.reserve(store,wallet.id);
    }

    Map<String,Object> refresh(VirtualWallet wallet) {
        var now=store.clock.instant();
        var old=store.db.queryForList("SELECT * FROM merchant_wallet_risk WHERE wallet_id=?",wallet.id);
        var row=old.isEmpty()?Map.<String,Object>of():old.get(0);
        Instant start=instant(row,"cycle_start");
        long limit=0;
        if (start==null || !now.isBefore(start.plus(CYCLE))) {
            Instant registered=registeredAt(wallet.id);
            long cycles=Math.max(0,Duration.between(registered,now).dividedBy(CYCLE));
            start=registered.plus(CYCLE.multipliedBy(cycles));
            if (cycles>0) limit=limit(wallet.id,start);
        } else limit=number(row,"debt_limit");
        var breached=instant(row,"breached_at");
        if (wallet.principal()>=-limit) breached=null;
        else if (breached==null) breached=now;
        Instant deadline=breached==null?null:breached.plus(GRACE);
        if (old.isEmpty()) {
            store.db.update("""
                    INSERT INTO merchant_wallet_risk(wallet_id,cycle_start,debt_limit,breached_at,suspend_at)
                    VALUES(?,?,?,?,?)
                    """,wallet.id,timestamp(start),limit,timestamp(breached),timestamp(deadline));
        } else if (!start.equals(instant(row,"cycle_start")) ||
                !java.util.Objects.equals(breached,instant(row,"breached_at"))) {
            store.db.update("""
                    UPDATE merchant_wallet_risk SET cycle_start=?,debt_limit=?,breached_at=?,suspend_at=?
                    WHERE wallet_id=?
                    """,timestamp(start),limit,timestamp(breached),timestamp(deadline),wallet.id);
        }
        return fields("debtLimit",money(limit),"nextCycleAt",start.plus(CYCLE),
                "excess",money(Math.max(0,-limit-wallet.principal())),"deadline",deadline,
                "suspended",deadline!=null && !now.isBefore(deadline));
    }
}

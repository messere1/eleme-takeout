package cn.edu.tju.takeout.wallet;

import static cn.edu.tju.takeout.wallet.WalletData.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 在钱包行锁内对照独立明细生成报告。仅报警，不自动改账。 */
@Service
public class WalletReconciliationService {
    private final WalletStore store;
    WalletReconciliationService(WalletStore store) { this.store=store; }

    private long sum(String sql,Object... args) {
        return store.db.queryForObject(sql,Long.class,args);
    }

    @Transactional
    public List<String> check(String id) {
        var row=store.one("SELECT * FROM wallets WHERE id=? FOR UPDATE",id);
        var wallet=new VirtualWallet(row);
        long owner=number(row,"owner_id");
        List<String> issues=new ArrayList<>();
        long delta=sum("SELECT COALESCE(SUM(delta),0) FROM wallet_principal_entries WHERE wallet_id=?",id);
        if (wallet.principal()!=Math.addExact(number(row,"opening_principal"),delta)
                || (!wallet.merchant() && wallet.principal()<0)) issues.add("本金与分录不符");
        if (wallet.bonus()!=sum("SELECT COALESCE(SUM(reward_left),0) FROM wallet_lots WHERE wallet_id=?",id))
            issues.add("赠金与批次不符");
        if (wallet.used()!=sum("SELECT COALESCE(SUM(outstanding),0) FROM wallet_debts WHERE wallet_id=?",id))
            issues.add("透支与债务不符");
        if (wallet.creditReward()>VirtualWallet.rewardCap(wallet.baseLimit())) issues.add("提额超限");
        long frozen=sum("SELECT COALESCE(SUM(amount),0) FROM wallet_withdrawals WHERE wallet_id=? AND status='PENDING'",id);
        if (wallet.merchant()) {
            if (!"CLOSED".equals(wallet.status())) store.risk.refresh(wallet);
            frozen+=sum("""
                    SELECT COALESCE(SUM(p.paid-p.refunded),0) FROM wallet_payments p
                    JOIN orders o ON o.id=p.order_id WHERE p.merchant_id=? AND o.status<>'COMPLETED'
                    """,owner);
        }
        if (wallet.frozen()!=frozen) issues.add("冻结与待结算明细不符");
        if (sum("""
                SELECT COUNT(*) FROM wallet_withdrawals w WHERE w.wallet_id=? AND (
                  (SELECT COUNT(*) FROM wallet_transactions t WHERE t.business_id=w.id
                    AND t.kind='WITHDRAWAL' AND t.status=w.status AND t.amount=w.amount)<>1
                  OR (SELECT COUNT(*) FROM wallet_transactions t WHERE t.business_id=w.id
                    AND t.kind='WITHDRAWAL_REVERSAL')<>CASE WHEN w.status='FAILED' THEN 1 ELSE 0 END
                  OR w.amount-w.fee-w.net<>(SELECT COALESCE(SUM(r.amount),0)
                    FROM wallet_bonus_recoveries r WHERE r.withdrawal_id=w.id)
                  OR w.deducted<>w.amount-w.fee-w.net+(SELECT COALESCE(SUM(a.bonus),0)
                    FROM wallet_reservations a WHERE a.withdrawal_id=w.id))
                """,id)>0) issues.add("提现或冲正异常");
        String party=wallet.merchant()?"p.merchant_id":"o.user_id";
        if (sum("SELECT COUNT(*) FROM wallet_payments p JOIN orders o ON o.id=p.order_id WHERE "+party+"""
                =? AND (p.paid<>p.principal+p.bonus+p.credit OR p.refunded>p.paid
                  OR p.refunded<>(SELECT COALESCE(SUM(r.amount),0) FROM wallet_refunds r
                                  WHERE r.order_id=p.order_id AND r.status='APPROVED')
                  OR p.paid<(SELECT COALESCE(SUM(r.amount),0) FROM wallet_refunds r
                            WHERE r.order_id=p.order_id AND r.status<>'REJECTED')
                  OR NOT EXISTS (SELECT 1 FROM wallet_transactions t WHERE t.id=p.tx_id
                                AND t.kind='ORDER_PAYMENT' AND t.amount=p.paid-COALESCE((SELECT delivery_fee FROM point_redemptions WHERE order_id=p.order_id),0) AND t.status='SUCCEEDED'))
                """,owner)>0) issues.add("支付或累计退款异常");
        if (sum("SELECT COUNT(*) FROM wallet_payments p JOIN orders o ON o.id=p.order_id "
                +"JOIN point_redemptions r ON r.order_id=p.order_id WHERE "+party+"""
                =? AND (p.paid<>r.total_points+r.delivery_fee
                  OR r.total_points<>(SELECT COALESCE(SUM(a.used_points),0) FROM point_allocations a WHERE a.spend_entry_id=r.spend_id)
                  OR p.refunded<>r.delivery_refunded+(SELECT COALESCE(SUM(a.returned_points),0)
                     FROM point_allocations a WHERE a.spend_entry_id=r.spend_id)
                  OR r.delivery_refunded<>(SELECT COALESCE(SUM(f.net),0) FROM wallet_refunds f
                     WHERE f.order_id=p.order_id AND f.status='APPROVED')
                  OR r.delivery_fee<>(SELECT COALESCE(SUM(t.amount),0) FROM wallet_transactions t
                     WHERE t.kind='DELIVERY_FEE' AND t.status='SUCCEEDED' AND t.business_id=CAST(p.order_id AS VARCHAR(64)))
                  OR r.delivery_refunded<>(SELECT COALESCE(SUM(t.amount),0) FROM wallet_transactions t
                     JOIN wallet_refunds f ON t.business_id=CAST(f.id AS VARCHAR(64))
                     WHERE t.kind='DELIVERY_REFUND' AND t.status='SUCCEEDED' AND f.order_id=p.order_id))
                """,owner)>0) issues.add("积分兑换与商家结算不符");
        String report=String.join("、",issues);
        var now=timestamp(store.clock.instant());
        if (store.db.update("UPDATE wallet_checks SET issues=?,checked_at=? WHERE wallet_id=?",report,now,id)==0)
            store.db.update("INSERT INTO wallet_checks(wallet_id,issues,checked_at) VALUES(?,?,?)",id,report,now);
        return issues;
    }
}

package cn.edu.tju.takeout.wallet;

import static cn.edu.tju.takeout.wallet.WalletData.*;
import cn.edu.tju.takeout.common.BusinessException;
import java.time.Duration;
import java.time.Instant;

/** 确认收货和解冻在同一事务内完成，历史订单也以解冻流水时间为准。 */
final class RefundWindow {
    private static final Duration WINDOW = Duration.ofHours(48);
    private RefundWindow() {}

    static void checkApplication(WalletStore store, String paymentId, Instant now) {
        var releases = store.db.queryForList("""
                SELECT created_at FROM wallet_transactions
                WHERE related_id=? AND kind='SETTLEMENT_RELEASE' AND status='SUCCEEDED'
                """, paymentId);
        if (releases.size()!=1) throw BusinessException.conflict("确认收货流水异常，请联系管理员核对");
        if (!now.isBefore(instant(releases.get(0),"created_at").plus(WINDOW)))
            throw BusinessException.conflict("确认收货已满48小时，退款申请已截止");
    }

    // 首个周期无欠款额度，保留退款期内剩余实付及期外仍待审的金额。
    static long reserve(WalletStore store,String wallet) {
        return store.db.queryForObject("""
                SELECT COALESCE(SUM(CASE WHEN t.created_at IS NULL OR t.created_at>?
                    THEN p.paid-p.refunded ELSE COALESCE((SELECT SUM(r.amount) FROM wallet_refunds r
                    WHERE r.order_id=p.order_id AND r.status='PENDING'),0) END),0)
                FROM wallet_payments p JOIN orders o ON o.id=p.order_id
                JOIN wallets w ON w.owner_id=p.merchant_id AND w.owner_type='MERCHANT'
                LEFT JOIN wallet_transactions t ON t.related_id=p.tx_id
                    AND t.kind='SETTLEMENT_RELEASE' AND t.status='SUCCEEDED'
                WHERE w.id=? AND o.status='COMPLETED' AND p.refunded<p.paid
                """, Long.class,timestamp(store.clock.instant().minus(WINDOW)),wallet);
    }

    static void checkMerchantClosure(WalletStore store, long merchant) {
        // 缺少确认凭证时不能假定已过期。全额退款的订单没有剩余责任。
        var blocked = store.db.queryForObject("""
                SELECT EXISTS (
                    SELECT 1 FROM wallet_payments p JOIN orders o ON o.id=p.order_id
                    LEFT JOIN wallet_transactions t ON t.related_id=p.tx_id
                      AND t.kind='SETTLEMENT_RELEASE' AND t.status='SUCCEEDED'
                    WHERE p.merchant_id=? AND o.status='COMPLETED' AND p.refunded<p.paid
                      AND (t.created_at IS NULL OR t.created_at>?)
                )
                """, Boolean.class, merchant, timestamp(store.clock.instant().minus(WINDOW)));
        if (Boolean.TRUE.equals(blocked))
            throw BusinessException.conflict("仍有订单处于收货后48小时退款期或缺少确认流水，暂不能注销");
    }
}

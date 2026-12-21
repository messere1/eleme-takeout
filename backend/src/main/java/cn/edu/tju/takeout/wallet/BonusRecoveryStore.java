package cn.edu.tju.takeout.wallet;

import static cn.edu.tju.takeout.wallet.WalletData.number;

import cn.edu.tju.takeout.common.BusinessException;
import org.springframework.jdbc.core.JdbcTemplate;

/** 仅为历史订单在钱包锁内匹配旧版提现扣款，金额单位为分。 */
final class BonusRecoveryStore {
    private final JdbcTemplate db;

    BonusRecoveryStore(JdbcTemplate db) {
        this.db = db;
    }

    // 旧库若无法唯一还原扣款归属，需先对账，不能猜测应给哪笔订单退本金。
    void checkHistory(long lot) {
        if (!db.queryForList("""
                SELECT w.id FROM wallet_reservations a JOIN wallet_withdrawals w ON w.id=a.withdrawal_id
                WHERE a.lot_id=? AND w.status IN ('PENDING','SUCCEEDED')
                  AND w.amount-w.fee-w.net > COALESCE((
                      SELECT SUM(r.amount) FROM wallet_bonus_recoveries r WHERE r.withdrawal_id=w.id
                  ),0)
                """, lot).isEmpty()) {
            throw BusinessException.conflict("历史提现的赠金扣款尚未完成对账");
        }
    }

    long refundAsPrincipal(long order, long lot, long amount) {
        checkHistory(lot);
        var rows = db.queryForList("""
                SELECT r.withdrawal_id,r.amount-r.refunded AS outstanding,w.status
                FROM wallet_bonus_recoveries r JOIN wallet_withdrawals w ON w.id=r.withdrawal_id
                WHERE r.order_id=? AND r.lot_id=? AND r.amount>r.refunded
                  AND w.status IN ('PENDING','SUCCEEDED')
                ORDER BY w.created_at,r.withdrawal_id
                """, order, lot);
        long principal = 0;
        for (var row : rows) {
            if ("PENDING".equals(row.get("status"))) {
                throw BusinessException.conflict("关联提现正在处理中，请在提现结束后重试退款审批");
            }
            long take = Math.min(amount-principal,number(row,"outstanding"));
            db.update("""
                    UPDATE wallet_bonus_recoveries SET refunded=refunded+?
                    WHERE withdrawal_id=? AND lot_id=? AND order_id=?
                    """, take, row.get("withdrawal_id"), lot, order);
            principal += take;
            if (principal == amount) break;
        }
        return principal;
    }
}

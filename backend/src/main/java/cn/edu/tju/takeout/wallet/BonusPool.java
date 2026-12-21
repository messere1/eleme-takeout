package cn.edu.tju.takeout.wallet;

import static cn.edu.tju.takeout.wallet.WalletData.*;
import cn.edu.tju.takeout.common.BusinessException;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;

/** 赠金池内按连续发放的一轮统计，消费只按订单实付，不按赠金支付额。调用方持有钱包行锁。 */
final class BonusPool {
    private final JdbcTemplate db;

    BonusPool(JdbcTemplate db) { this.db=db; }

    String current(String wallet) {
        return db.queryForList("""
                SELECT bonus_group FROM wallet_lots WHERE wallet_id=?
                AND bonus_group IS NOT NULL ORDER BY id DESC LIMIT 1
                """,String.class,wallet).stream().findFirst().orElse(null);
    }

    List<String> activeGroups(String wallet) {
        return db.queryForList("""
                SELECT bonus_group FROM wallet_lots
                WHERE wallet_id=? AND bonus_group IS NOT NULL AND reward_left>0
                GROUP BY bonus_group
                ORDER BY MIN(id) ASC
                """,String.class,wallet);
    }

    private boolean consumed(String group) {
        return db.queryForObject("SELECT COUNT(*) FROM wallet_payments WHERE bonus_group=? AND paid>refunded",
                Long.class,group)>0;
    }

    String grant(String wallet,String source) {
        String group=current(wallet);
        if (group==null || consumed(group) || rule(wallet,group).remaining()==0) return source;
        return group;
    }

    record Rule(long remaining,long threshold,long withdrawn,boolean consumed) {
        boolean clear(long request) { return remaining>0 && !consumed && withdrawn+request>=threshold; }
        Map<String,Object> view() {
            return fields("remaining",money(remaining),"threshold",money(threshold),
                    "withdrawn",money(withdrawn),"consumed",consumed);
        }
    }

    Rule rule(String wallet,String group) {
        var pool=db.queryForMap("""
                SELECT COALESCE(SUM(reward),0) AS granted,COALESCE(SUM(reward_left),0) AS balance
                FROM wallet_lots WHERE wallet_id=? AND bonus_group=?
                """,wallet,group);
        long withdrawn=db.queryForObject("""
                SELECT COALESCE(SUM(w.amount),0) FROM wallet_withdrawals w
                WHERE w.wallet_id=? AND w.status='SUCCEEDED' AND w.bonus_group IS NOT NULL
                AND (
                    w.bonus_group=?
                    OR (SELECT MIN(l2.id) FROM wallet_lots l2 WHERE l2.wallet_id=? AND l2.bonus_group=w.bonus_group)
                       >= (SELECT MIN(l1.id) FROM wallet_lots l1 WHERE l1.wallet_id=? AND l1.bonus_group=?)
                )
                """,Long.class,wallet,group,wallet,wallet,group);
        long granted=number(pool,"granted");
        return new Rule(number(pool,"balance"),granted+(granted+1)/2,withdrawn,consumed(group));
    }

    void clear(String wallet,String group,String request) {
        if (request!=null) {
            db.update("""
                    INSERT INTO wallet_reservations(withdrawal_id,lot_id,principal,bonus)
                    SELECT ?,id,0,reward_left FROM wallet_lots
                    WHERE wallet_id=? AND bonus_group=? AND reward_left>0
                    """,request,wallet,group);
        }
        db.update("UPDATE wallet_lots SET reward_left=0 WHERE wallet_id=? AND bonus_group=?",wallet,group);
    }

    // 全额退款撤销消费资格，防止先消费免扣、提现、再退款恢复整池。
    long afterRefund(String wallet,String group) {
        if (group==null || consumed(group)) return 0;
        if (db.queryForObject("""
                SELECT COUNT(*) FROM wallet_withdrawals w
                WHERE w.wallet_id=? AND w.status='PENDING' AND w.bonus_group IS NOT NULL
                AND (
                    w.bonus_group=?
                    OR (SELECT MIN(l2.id) FROM wallet_lots l2 WHERE l2.wallet_id=? AND l2.bonus_group=w.bonus_group)
                       >= (SELECT MIN(l1.id) FROM wallet_lots l1 WHERE l1.wallet_id=? AND l1.bonus_group=?)
                )
                """,Long.class,wallet,group,wallet,wallet,group)>0)
            throw BusinessException.conflict("关联提现处理中，请结束后重试退款审批");
        var rule=rule(wallet,group);
        if (!rule.clear(0)) return 0;
        clear(wallet,group,null);
        return rule.remaining();
    }
}

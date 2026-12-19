package cn.edu.tju.takeout.wallet;

import static cn.edu.tju.takeout.wallet.WalletData.*;
import cn.edu.tju.takeout.common.BusinessException;
import cn.edu.tju.takeout.common.PageRequest;
import java.time.Clock;
import java.util.*;
import java.util.function.Function;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
class WalletStore {
    final JdbcTemplate db;
    final Clock clock;
    // 在钱包行锁内追踪每笔支付消耗的赠金，避免提现时扣到另一批充值的赠金。
    void spendBonus(String wallet,long order,long amount) {
        if (amount==0) return;
        for (var lot:db.queryForList("SELECT id,reward_left FROM wallet_lots WHERE wallet_id=? AND reward_left>0 ORDER BY id",wallet)) {
            long spend=Math.min(amount,number(lot,"reward_left"));
            db.update("UPDATE wallet_lots SET reward_left=reward_left-? WHERE id=?",spend,lot.get("id"));
            db.update("INSERT INTO wallet_bonus_spend(order_id,lot_id,spent) VALUES(?,?,?)",order,lot.get("id"),spend);
            amount-=spend;
            if (amount==0) return;
        }
        throw new IllegalStateException("赠金批次余额不平");
    }

    void restoreBonus(long order,long amount) {
        if (amount==0) return;
        for (var lot:db.queryForList("SELECT * FROM wallet_bonus_spend WHERE order_id=? AND restored<spent ORDER BY lot_id",order)) {
            long restore=Math.min(amount,number(lot,"spent")-number(lot,"restored"));
            db.update("UPDATE wallet_lots SET reward_left=reward_left+? WHERE id=?",restore,lot.get("lot_id"));
            db.update("UPDATE wallet_bonus_spend SET restored=restored+? WHERE order_id=? AND lot_id=?",restore,order,lot.get("lot_id"));
            amount-=restore;
            if (amount==0) return;
        }
        throw new IllegalStateException("赠金退款超过支付记录");
    }

    WalletStore(JdbcTemplate db, Clock clock) {
        this.db = db;
        this.clock = clock;
    }

    Map<String,Object> one(String sql, Object... args) {
        return db.queryForList(sql,args).stream().findFirst()
                .orElseThrow(() -> BusinessException.notFound("资源不存在"));
    }

    Map<String,Object> page(String source, String sort, List<Object> args, PageRequest page,
                            Function<Map<String,Object>,Map<String,Object>> view) {
        long count = db.queryForObject("SELECT COUNT(*) FROM "+source,Long.class,args.toArray());
        var items = db.queryForList("SELECT * FROM "+source+" ORDER BY "+sort+" LIMIT "+page.size()
                +" OFFSET "+page.offset(),args.toArray()).stream().map(view).toList();
        return page.result(items,count);
    }

    String owner(String role, long owner) {
        return (String) one("SELECT id FROM wallets WHERE owner_type=? AND owner_id=? AND status<>'CLOSED'",
                role,owner).get("id");
    }

    VirtualWallet lock(String id) {
        return new VirtualWallet(one("SELECT * FROM wallets WHERE id=? AND status<>'CLOSED' FOR UPDATE",id));
    }

    record Pair(VirtualWallet from, VirtualWallet to) {}
    Pair pair(String from, String to) {
        if (from.equals(to)) throw invalid("不能向本人转账");
        if (from.compareTo(to)<0) return new Pair(lock(from),lock(to));
        VirtualWallet second = lock(to);
        return new Pair(lock(from),second);
    }

    void save(VirtualWallet w) {
        if (db.update("""
                UPDATE wallets SET principal=?,bonus=?,frozen=?,used_credit=?,version=version+1
                WHERE id=? AND version=?
                """,w.principal(),w.bonus(),w.frozen(),w.used(),w.id,w.version)!=1)
            throw conflict("VERSION_CONFLICT","钱包版本冲突");
    }

    String record(String type, long amount, String from, String to, String business, String related) {
        String tx = id();
        db.update("""
                INSERT INTO wallet_transactions(id,kind,status,amount,sender,recipient,business_id,related_id,created_at)
                VALUES(?,?,?,?,?,?,?,?,?)
                """,tx,type,"WITHDRAWAL".equals(type)?"PENDING":"SUCCEEDED",amount,from,to,business,related,timestamp(clock.instant()));
        return tx;
    }

    void audit(long actor,String action,String target,String reason) {
        db.update("INSERT INTO wallet_audit(admin_id,action,target,reason) VALUES(?,?,?,?)",actor,action,target,reason);
    }
}

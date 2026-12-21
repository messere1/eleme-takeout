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
    final BonusRecoveryStore recoveries;
    final BonusPool pool;
    final MerchantRisk risk;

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

    // restored 包含已按本金退回的部分，只有未扣回金额才能重新成为可消费赠金。
    long restoreBonus(long order,long amount) {
        if (amount==0) return 0;
        long principal = 0;
        for (var lot:db.queryForList("SELECT * FROM wallet_bonus_spend WHERE order_id=? AND restored<spent ORDER BY lot_id",order)) {
            long restore=Math.min(amount,number(lot,"spent")-number(lot,"restored"));
            long cash = recoveries.refundAsPrincipal(order,number(lot,"lot_id"),restore);
            principal += cash;
            if (restore > cash) {
                db.update("UPDATE wallet_lots SET reward_left=reward_left+? WHERE id=?",restore-cash,lot.get("lot_id"));
            }
            db.update("UPDATE wallet_bonus_spend SET restored=restored+? WHERE order_id=? AND lot_id=?",restore,order,lot.get("lot_id"));
            amount-=restore;
            if (amount==0) return principal;
        }
        throw new IllegalStateException("赠金退款超过支付记录");
    }

    WalletStore(JdbcTemplate db, Clock clock) {
        this.db = db;
        this.pool = new BonusPool(db);
        this.risk = new MerchantRisk(this);
        this.recoveries = new BonusRecoveryStore(db);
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

    // 先锁钱包再查询。回调先锁提现单，因此这里仅做普通读，避免反向加锁。
    String pendingWithdrawalId(String walletId) {
        return db.queryForList("""
                SELECT id FROM wallet_withdrawals
                WHERE wallet_id=? AND status='PENDING'
                ORDER BY created_at,id LIMIT 1
                """, String.class, walletId).stream().findFirst().orElse(null);
    }

    record OrderWallets(VirtualWallet customer, VirtualWallet merchant) {}

    // 支付和退款都按钱包号顺序加锁，双方身份由订单或支付快照确定。
    OrderWallets lockOrderWallets(long customerId, long merchantId) {
        String customer = owner("CUSTOMER", customerId);
        String merchant = owner("MERCHANT", merchantId);
        if (customer.compareTo(merchant) < 0) {
            return new OrderWallets(lock(customer), lock(merchant));
        }
        VirtualWallet seller = lock(merchant);
        return new OrderWallets(lock(customer), seller);
    }

    void save(VirtualWallet w) {
        if (db.update("""
                UPDATE wallets SET principal=?,bonus=?,frozen=?,used_credit=?,
                    credit_limit=?,credit_reward=?,version=version+1
                WHERE id=? AND version=?
                """,w.principal(),w.bonus(),w.frozen(),w.used(),w.limit(),w.creditReward(),w.id,w.version)!=1)
            throw conflict("VERSION_CONFLICT","钱包版本冲突");
        if (w.merchant()) risk.refresh(w);
    }

    String record(String type, long amount, String from, String to, String business, String related) {
        String tx = id();
        db.update("""
                INSERT INTO wallet_transactions(id,kind,status,amount,sender,recipient,business_id,related_id,created_at)
                VALUES(?,?,?,?,?,?,?,?,?)
                """,tx,type,"WITHDRAWAL".equals(type)?"PENDING":"SUCCEEDED",amount,from,to,business,related,timestamp(clock.instant()));
        return tx;
    }

    // 以业务单据中的本金分量记账，避免用钱包余额差额反推流水。
    void postPrincipal(String wallet,String transaction,long delta) {
        db.update("INSERT INTO wallet_principal_entries(wallet_id,tx_id,delta) VALUES(?,?,?)",
                wallet,transaction,delta);
    }

    void audit(long actor,String action,String target,String reason) {
        db.update("INSERT INTO wallet_audit(admin_id,action,target,reason) VALUES(?,?,?,?)",actor,action,target,reason);
    }
}

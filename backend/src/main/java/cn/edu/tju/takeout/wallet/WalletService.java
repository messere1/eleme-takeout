package cn.edu.tju.takeout.wallet;

import static cn.edu.tju.takeout.wallet.WalletData.*;
import cn.edu.tju.takeout.auth.UserPrincipal;
import cn.edu.tju.takeout.common.BusinessException;
import cn.edu.tju.takeout.common.PageRequest;
import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class WalletService {
    private final WalletStore store;
    private final WalletCredit credit;
    private static final Set<String> TYPES=Set.of("RECHARGE","BONUS","WITHDRAWAL","WITHDRAWAL_REVERSAL",
            "DELIVERY_FEE","DELIVERY_REFUND","BONUS_FORFEIT","BONUS_RECOVERY","TRANSFER","ORDER_PAYMENT","SETTLEMENT_RELEASE","REFUND","REPAYMENT","INTEREST");

    @Value("${takeout.wallet.channel:SUCCESS}")
    private String channel;
    @Value("${takeout.wallet.recharge-channel:SUCCESS}")
    private String rechargeChannel;

    WalletService(WalletStore store,WalletCredit credit) {
        this.store=store;
        this.credit=credit;
    }

    @Transactional
    public void open(String role,long owner) {
        store.db.update("""
                INSERT INTO wallets(id,owner_type,owner_id) VALUES(?,?,?)
                ON CONFLICT DO NOTHING
                """,id(),role,owner);
    }

    @Transactional
    public void close(String role,long owner) {
        close(role,owner,null);
    }

    @Transactional
    public void close(String role,long owner,String forfeitBonus) {
        var ids=store.db.queryForList("SELECT id FROM wallets WHERE owner_type=? AND owner_id=?",String.class,role,owner);
        if (ids.isEmpty()) return;
        var w=store.lock(ids.get(0));
        w.checkClose();
        // 持有钱包锁后复查，不反向锁订单，避免与退款的订单→钱包锁序冲突。
        String activeOrders = "CUSTOMER".equals(role)
                ? "SELECT COUNT(*) FROM orders WHERE user_id=? AND status NOT IN ('COMPLETED','CANCELLED')"
                : """
                  SELECT COUNT(*) FROM orders o JOIN shops s ON s.id=o.shop_id
                  WHERE s.merchant_id=? AND o.status NOT IN ('COMPLETED','CANCELLED')
                  """;
        if (store.db.queryForObject(activeOrders,Long.class,owner)>0)
            throw BusinessException.conflict("存在进行中订单，暂不能注销");
        if (store.pendingWithdrawalId(w.id)!=null) throw BusinessException.conflict("请等待提现处理完成");
        String column = "CUSTOMER".equals(role) ? "user_id" : "merchant_id";
        if (store.db.queryForObject("SELECT COUNT(*) FROM wallet_refunds WHERE status='PENDING' AND " + column + "=?",
                Long.class,owner)>0) throw BusinessException.conflict("请先处理待审退款");
        if (store.db.queryForObject("SELECT COUNT(*) FROM wallet_debts WHERE wallet_id=? AND (outstanding>0 OR interest>0)",
                Long.class,w.id)>0) throw BusinessException.conflict("请先结清透支本金和利息");
        if ("MERCHANT".equals(role)) RefundWindow.checkMerchantClosure(store,owner);
        if (w.bonus()>0) {
            if (!money(w.bonus()).equals(forfeitBonus))
                throw conflict("BONUS_CONFIRMATION_REQUIRED","注销将永久放弃剩余赠金，请核对金额后确认");
            long total = store.db.queryForObject(
                    "SELECT COALESCE(SUM(reward_left),0) FROM wallet_lots WHERE wallet_id=?",Long.class,w.id);
            if (total!=w.bonus()) throw BusinessException.conflict("赠金批次余额不平，请先对账");
            store.db.update("UPDATE wallet_lots SET reward_left=0 WHERE wallet_id=?",w.id);
            store.record("BONUS_FORFEIT",w.bonus(),w.id,"PLATFORM",w.id,null);
        }
        store.db.update("UPDATE wallets SET status='CLOSED',bonus=0,version=version+1 WHERE id=?",w.id);
    }

    private String mine(UserPrincipal actor) { return store.owner(actor.role(),actor.userId()); }

    private VirtualWallet currentWallet(UserPrincipal actor) {
        VirtualWallet w = store.lock(mine(actor));
        credit.accrue(w);
        return w;
    }

    @Transactional
    public Object debts(UserPrincipal actor, PageRequest page) {
        return credit.list(currentWallet(actor), page);
    }

    @Transactional
    public Object debt(UserPrincipal actor, long orderId) {
        if (orderId <= 0) throw invalid("orderId");
        return credit.detail(currentWallet(actor), orderId);
    }

    @Transactional
    public Object summary(UserPrincipal actor) {
        VirtualWallet w = currentWallet(actor);
        var summary = credit.view(w);
        if (w.merchant()) summary.put("merchantRisk",store.risk.refresh(w));
        String group=store.pool.current(w.id);
        if (group!=null) summary.put("bonusPolicy",store.pool.rule(w.id,group).view());
        summary.put("pendingWithdrawalId", store.pendingWithdrawalId(w.id));
        return summary;
    }

    private Map<String,Object> rule() {
        return store.db.queryForList("SELECT * FROM wallet_rules WHERE effective_at<=? ORDER BY effective_at DESC LIMIT 1",
                timestamp(store.clock.instant())).stream().findFirst().orElseThrow(WalletData::unavailable);
    }

    private void checkChannel(JsonNode body) {
        if (!"SIMULATED".equals(text(body,"channel",20))) throw invalid("channel");
        if (!Set.of("SUCCESS","FAILED","PENDING").contains(channel)) throw unavailable();
    }

    Object recharge(UserPrincipal actor,JsonNode body) {
        long value=amount(body);
        if (!"SIMULATED".equals(text(body,"channel",20))) throw invalid("channel");
        if (!"SUCCESS".equals(rechargeChannel)) throw unavailable();
        var w=store.lock(mine(actor));
        w.requireActive();
        var rule=rule();
        long award = 0;
        if (!w.merchant()) {
            long multiples = value / number(rule, "threshold_cents");
            try {
                award = Math.multiplyExact(multiples, number(rule, "bonus_cents"));
                Math.addExact(value, award);
                Math.addExact(w.bonus(), award);
            } catch (ArithmeticException overflow) {
                throw invalid("充值赠金超出金额范围");
            }
        }
        String business=id();
        w.credit(value,award);
        store.save(w);
        String tx=store.record("RECHARGE",value,"PLATFORM",w.id,business,null);
        store.postPrincipal(w.id,tx,value);
        if (award>0) store.record("BONUS",award,"PLATFORM",w.id,business,tx);
        store.db.update("""
                INSERT INTO wallet_lots(wallet_id,source_id,original,reward,remaining,reward_left,rule_version,bonus_group)
                VALUES(?,?,?,?,?,?,?,?)
                """,w.id,tx,value,award,value,award,rule.get("version"),award>0?store.pool.grant(w.id,tx):null);
        return fields("id",business,"status","SUCCEEDED","amount",money(value),"bonusAmount",money(award),
                "creditedAmount",money(value+award),"ruleVersion",rule.get("version"),"transactionId",tx,
                "createdAt",store.clock.instant());
    }

    Object repay(UserPrincipal actor,JsonNode body) {
        long value=amount(body);
        return credit.repay(store.lock(mine(actor)),value);
    }

    Object withdraw(UserPrincipal actor,JsonNode body) {
        long value=amount(body);
        checkChannel(body);
        var w=store.lock(mine(actor));
        w.requireActive();
        if (store.pendingWithdrawalId(w.id) != null) {
            throw BusinessException.conflict("已有提现正在处理，请等待处理结束后再申请");
        }
        if (value>w.principal()) throw insufficient();
        if (value>w.principal()-store.risk.reserve(w))
            throw BusinessException.conflict("商家注册首个30天需预留可退款金额，请在退款期结束后提现");
        var rule=rule();
        long fee=rate(value,number(rule,"fee_bps"));
        String group=store.pool.current(w.id);
        List<String> toClear=new ArrayList<>();
        long removed=0;
        for (String activeGroup:store.pool.activeGroups(w.id)) {
            var pool=store.pool.rule(w.id,activeGroup);
            if (pool.clear(value)) {
                toClear.add(activeGroup);
                removed+=pool.remaining();
            }
        }
        long net=value-fee;
        if (net<=0) throw BusinessException.conflict("提现净额必须为正");
        w.debit(value,removed);
        w.freeze(value);
        store.save(w);
        String request=id();
        String tx=store.record("WITHDRAWAL",value,w.id,"PLATFORM",request,null);
        store.postPrincipal(w.id,tx,-value);
        store.db.update("""
                INSERT INTO wallet_withdrawals(id,wallet_id,amount,fee,deducted,net,rule_version,status,created_at,bonus_group)
                VALUES(?,?,?,?,?,?,?,'PENDING',?,?)
                """,request,w.id,value,fee,removed,net,rule.get("version"),timestamp(store.clock.instant()),group);
        for (String clearedGroup:toClear) store.pool.clear(w.id,clearedGroup,request);
        return withdrawal(actor,request);
    }

    @Transactional
    public void reconcile(String request,boolean success) {
        var row=store.one("SELECT * FROM wallet_withdrawals WHERE id=? FOR UPDATE",request);
        if (!"PENDING".equals(row.get("status"))) return;
        var w=store.lock((String)row.get("wallet_id"));
        long value=number(row,"amount");
        w.unfreeze(value);
        String status=success?"SUCCEEDED":"FAILED";
        var tx=store.one("SELECT id FROM wallet_transactions WHERE business_id=? AND kind='WITHDRAWAL'",request);
        if (!success) {
            long reward=0;
            for (var r:store.db.queryForList("SELECT * FROM wallet_reservations WHERE withdrawal_id=?",request)) {
                store.db.update("UPDATE wallet_lots SET remaining=remaining+?,reward_left=reward_left+? WHERE id=?",
                        r.get("principal"),r.get("bonus"),r.get("lot_id"));
                reward+=number(r,"bonus");
            }
            w.credit(value,reward);
            String reversal=store.record("WITHDRAWAL_REVERSAL",value,"PLATFORM",w.id,request,(String)tx.get("id"));
            store.postPrincipal(w.id,reversal,value);
        }
        store.save(w);
        store.db.update("UPDATE wallet_transactions SET status=? WHERE id=?",status,tx.get("id"));
        store.db.update("UPDATE wallet_withdrawals SET status=?,finished_at=? WHERE id=?",status,timestamp(store.clock.instant()),request);
    }

    Object withdrawal(UserPrincipal actor,String request) {
        var r=store.one("""
                SELECT w.*,t.id AS tx FROM wallet_withdrawals w JOIN wallet_transactions t
                ON t.business_id=w.id AND t.kind='WITHDRAWAL' WHERE w.id=?
                """,request);
        if (!mine(actor).equals(r.get("wallet_id"))) throw BusinessException.forbidden("无权查看该提现");
        return fields("id",request,"status",r.get("status"),"amount",money(number(r,"amount")),
                "feeAmount",money(number(r,"fee")),"bonusDeducted",money(number(r,"deducted")),
                "netAmount",money(number(r,"net")),"ruleVersion",r.get("rule_version"),"transactionId",r.get("tx"),
                "createdAt",instant(r,"created_at"),"finishedAt",instant(r,"finished_at"));
    }

    private Map<String,Object> entry(Map<String,Object> r) {
        return fields("id",r.get("id"),"type",r.get("kind"),"status",r.get("status"),
                "amount",money(number(r,"amount")),"currency","CNY","fromWalletId",r.get("sender"),
                "toWalletId",r.get("recipient"),"businessId",r.get("business_id"),
                "relatedTransactionId",r.get("related_id"),"createdAt",instant(r,"created_at"));
    }

    Object transaction(UserPrincipal actor,String tx) {
        var row=store.one("SELECT * FROM wallet_transactions WHERE id=?",tx);
        String self=mine(actor);
        if (!self.equals(row.get("sender")) && !self.equals(row.get("recipient")))
            throw BusinessException.forbidden("无权查看该流水");
        return entry(row);
    }

    Object history(UserPrincipal actor,String type,Instant from,Instant to,PageRequest page) {
        if (type!=null && !TYPES.contains(type) || from!=null && to!=null && !from.isBefore(to)) throw invalid("筛选条件");
        String self=mine(actor);
        List<Object> args=new ArrayList<>(List.of(self,self));
        String source="wallet_transactions WHERE (sender=? OR recipient=?)";
        if (type!=null) { source+=" AND kind=?"; args.add(type); }
        if (from!=null) { source+=" AND created_at>=?"; args.add(timestamp(from)); }
        if (to!=null) { source+=" AND created_at<?"; args.add(timestamp(to)); }
        return store.page(source,"created_at DESC,id DESC",args,page,this::entry);
    }

    @Transactional
    public void accrue(String id) { credit.accrue(store.lock(id)); }
}

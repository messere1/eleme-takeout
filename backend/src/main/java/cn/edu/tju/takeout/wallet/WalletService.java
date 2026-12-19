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
            "TRANSFER","ORDER_PAYMENT","SETTLEMENT_RELEASE","REFUND","REPAYMENT","INTEREST");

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
                INSERT INTO wallets(id,owner_type,owner_id) SELECT ?,?,?
                WHERE NOT EXISTS (SELECT 1 FROM wallets WHERE owner_type=? AND owner_id=?)
                """,id(),role,owner,role,owner);
    }

    @Transactional
    public void close(String role,long owner) {
        var ids=store.db.queryForList("SELECT id FROM wallets WHERE owner_type=? AND owner_id=?",String.class,role,owner);
        if (ids.isEmpty()) return;
        var w=store.lock(ids.get(0));
        w.checkClose();
        String column = "CUSTOMER".equals(role) ? "user_id" : "merchant_id";
        if (store.db.queryForObject("SELECT COUNT(*) FROM wallet_refunds WHERE status='PENDING' AND " + column + "=?",
                Long.class,owner)>0) throw BusinessException.conflict("请先处理待审退款");
        if (store.db.queryForObject("SELECT COUNT(*) FROM wallet_debts WHERE wallet_id=? AND interest>0",
                Long.class,w.id)>0) throw BusinessException.conflict("请先结清利息");
        store.db.update("UPDATE wallets SET status='CLOSED',version=version+1 WHERE id=?",w.id);
    }

    private String mine(UserPrincipal actor) { return store.owner(actor.role(),actor.userId()); }

    @Transactional
    public Object summary(UserPrincipal actor) {
        VirtualWallet w=store.lock(mine(actor));
        credit.accrue(w);
        return credit.view(w);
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
        long award=value>=number(rule,"threshold_cents")?number(rule,"bonus_cents"):0;
        String business=id();
        w.credit(value,award);
        store.save(w);
        String tx=store.record("RECHARGE",value,"PLATFORM",w.id,business,null);
        if (award>0) store.record("BONUS",award,"PLATFORM",w.id,business,tx);
        store.db.update("""
                INSERT INTO wallet_lots(wallet_id,source_id,original,reward,remaining,reward_left,rule_version)
                VALUES(?,?,?,?,?,?,?)
                """,w.id,tx,value,award,value,award,rule.get("version"));
        return fields("id",business,"status","SUCCEEDED","amount",money(value),"bonusAmount",money(award),
                "creditedAmount",money(value+award),"ruleVersion",rule.get("version"),"transactionId",tx,
                "createdAt",store.clock.instant());
    }

    Object transfer(UserPrincipal actor,JsonNode body) {
        long value=amount(body);
        String target=text(body,"recipientWalletId",64);
        if (!target.matches("[A-Za-z0-9_-]+")) throw invalid("recipientWalletId");
        var pair=store.pair(mine(actor),target);
        pair.from().requireActive();
        pair.to().requireActive();
        pair.from().debit(value,0);
        pair.to().credit(value,0);
        store.save(pair.from());
        store.save(pair.to());
        String tx=store.record("TRANSFER",value,pair.from().id,target,id(),null);
        return transaction(actor,tx);
    }

    Object repay(UserPrincipal actor,JsonNode body) {
        long value=amount(body);
        return credit.repay(store.lock(mine(actor)),value);
    }

    private record Reservation(long lot,long principal,long bonus) {}

    Object withdraw(UserPrincipal actor,JsonNode body) {
        long value=amount(body);
        checkChannel(body);
        var w=store.lock(mine(actor));
        w.requireActive();
        if (value>w.principal()) throw insufficient();
        var rule=rule();
        long fee=rate(value,number(rule,"fee_bps"));
        long left=value, removed=0, consumed=0, available=w.bonus();
        var reservations=new ArrayList<Reservation>();
        for (var lot:store.db.queryForList("SELECT * FROM wallet_lots WHERE wallet_id=? AND remaining>0 ORDER BY id",w.id)) {
            if (left==0) break;
            long original=number(lot,"original"), remaining=number(lot,"remaining");
            long cash=Math.min(left,remaining), reward=number(lot,"reward");
            // 累计目标之差保证最后一笔结清尾差。
            long take=ratio(reward,original-remaining+cash,original)-ratio(reward,original-remaining,original);
            long fromBonus=Math.min(available,Math.min(take,number(lot,"reward_left")));
            consumed+=take-fromBonus;
            removed+=fromBonus;
            available-=fromBonus;
            reservations.add(new Reservation(number(lot,"id"),cash,fromBonus));
            left-=cash;
        }
        long net=value-fee-consumed;
        if (net<=0) throw BusinessException.conflict("提现净额必须为正");
        w.debit(value,removed);
        w.freeze(value);
        store.save(w);
        String request=id();
        String tx=store.record("WITHDRAWAL",value,w.id,"PLATFORM",request,null);
        store.db.update("""
                INSERT INTO wallet_withdrawals(id,wallet_id,amount,fee,deducted,net,rule_version,status,created_at)
                VALUES(?,?,?,?,?,?,?,'PENDING',?)
                """,request,w.id,value,fee,removed+consumed,net,rule.get("version"),timestamp(store.clock.instant()));
        for (var r:reservations) {
            store.db.update("INSERT INTO wallet_reservations VALUES(?,?,?,?)",request,r.lot,r.principal,r.bonus);
            store.db.update("UPDATE wallet_lots SET remaining=remaining-?,reward_left=reward_left-? WHERE id=?",
                    r.principal,r.bonus,r.lot);
        }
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
            store.record("WITHDRAWAL_REVERSAL",value,"PLATFORM",w.id,request,(String)tx.get("id"));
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

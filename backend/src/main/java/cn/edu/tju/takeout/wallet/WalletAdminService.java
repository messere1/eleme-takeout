package cn.edu.tju.takeout.wallet;

import static cn.edu.tju.takeout.wallet.WalletData.*;
import cn.edu.tju.takeout.common.PageRequest;
import com.fasterxml.jackson.databind.JsonNode;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class WalletAdminService {
    private final WalletStore store;
    private final WalletCredit credit;
    WalletAdminService(WalletStore store,WalletCredit credit) { this.store=store; this.credit=credit; }

    private Map<String,Object> rule(Map<String,Object> row) {
        return fields("version",row.get("version"),"minRechargeAmount",money(number(row,"threshold_cents")),
                "bonusAmount",money(number(row,"bonus_cents")),"withdrawFeeBps",row.get("fee_bps"),
                "effectiveFrom",instant(row,"effective_at"),"createdAt",instant(row,"created_at"));
    }

    Object rules(PageRequest page) {
        return store.page("wallet_rules","effective_at DESC",List.of(),page,this::rule);
    }

    Object publish(long admin,JsonNode body) {
        long threshold=amount(body,"minRechargeAmount",false), bonus=amount(body,"bonusAmount",true);
        long fee=integer(body,"withdrawFeeBps",0,9999);
        Instant effective;
        try { effective=Instant.parse(text(body,"effectiveFrom",50)).truncatedTo(java.time.temporal.ChronoUnit.MICROS); }
        catch (DateTimeException e) { throw invalid("effectiveFrom"); }
        store.db.update("INSERT INTO wallet_rules(threshold_cents,bonus_cents,fee_bps,effective_at) VALUES(?,?,?,?)",
                threshold,bonus,fee,timestamp(effective));
        var result=rule(store.one("SELECT * FROM wallet_rules WHERE effective_at=?",timestamp(effective)));
        store.audit(admin,"RULE",result.get("version").toString(),null);
        return result;
    }

    private Map<String,Object> summary(Map<String,Object> row) {
        return fields("walletId",row.get("id"),"ownerType",row.get("owner_type"),"ownerId",row.get("owner_id"),
                "status",row.get("status"),"version",row.get("version"),"creditPolicy",policy(new VirtualWallet(row)));
    }

    Object wallets(String type, Long owner,String status,PageRequest page) {
        String source="wallets WHERE status<>'CLOSED'";
        List<Object> args=new ArrayList<>();
        if (type!=null) {
            if (!Set.of("CUSTOMER","MERCHANT").contains(type)) throw invalid("ownerType");
            source+=" AND owner_type=?"; args.add(type);
        }
        if (owner!=null) {
            if (type==null || owner<1) throw invalid("ownerId");
            source+=" AND owner_id=?"; args.add(owner);
        }
        if (status!=null) {
            if (!Set.of("ACTIVE","RESTRICTED").contains(status)) throw invalid("status");
            source+=" AND status=?"; args.add(status);
        }
        return store.page(source,"id",args,page,this::summary);
    }

    Object detail(String id) {
        return summary(store.one("SELECT * FROM wallets WHERE id=? AND status<>'CLOSED'",id));
    }

    private Map<String,Object> policy(VirtualWallet w) {
        return fields("vip",w.vip,"creditLimit",money(w.baseLimit()),
                "creditReward",money(w.creditReward()),"totalCreditLimit",money(w.limit()),"graceDays",w.graceDays,
                "dailyInterestBps",w.dailyBps,"version",w.version);
    }

    private VirtualWallet current(String id,JsonNode body) {
        long expected=integer(body,"expectedVersion",0,Long.MAX_VALUE);
        var w=store.lock(id);
        if (w.version!=expected) throw conflict("VERSION_CONFLICT","版本已更新，请刷新");
        return w;
    }

    @Transactional
    public Object changePolicy(long actor,String id,JsonNode body) {
        long limit=amount(body,"creditLimit",true);
        long days=integer(body,"graceDays",1,365), bps=integer(body,"dailyInterestBps",0,1000);
        if (!body.path("vip").isBoolean()) throw invalid("vip");
        var wallet = current(id,body);
        if (wallet.merchant()) throw conflict("BUSINESS_CONFLICT","商家钱包不支持授信透支配置");
        long reward = Math.min(wallet.creditReward(),VirtualWallet.rewardCap(limit));
        wallet.validateLimit(limit + reward);
        store.db.update("""
                UPDATE wallets SET vip=?,credit_limit=?,credit_reward=?,grace_days=?,daily_bps=?,version=version+1 WHERE id=?
                """,body.get("vip").booleanValue(),limit+reward,reward,days,bps,id);
        store.audit(actor,"CREDIT_POLICY",id,null);
        return policy(store.lock(id));
    }

    @Transactional
    public Object changeStatus(long actor,String id,JsonNode body) {
        String status=text(body,"status",12), reason=text(body,"reason",255).trim();
        if (!Set.of("ACTIVE","RESTRICTED").contains(status)) throw invalid("status");
        current(id,body);
        store.db.update("UPDATE wallets SET status=?,version=version+1 WHERE id=?",status,id);
        store.audit(actor,"STATUS",id,reason);
        var updated=store.lock(id);
        credit.accrue(updated);
        return credit.view(updated);
    }
}

package cn.edu.tju.takeout.wallet;

import static cn.edu.tju.takeout.wallet.WalletData.*;
import cn.edu.tju.takeout.common.BusinessException;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Service;

@Service
class WalletCredit {
    private final WalletStore store;
    WalletCredit(WalletStore store) { this.store=store; }

    void borrow(VirtualWallet wallet,long order,long amount) {
        if (amount==0) return;
        var due=store.clock.instant().plus(Duration.ofDays(wallet.graceDays));
        store.db.update("""
                INSERT INTO wallet_debts(order_id,wallet_id,outstanding,rate_bps,due_at,charged_through)
                VALUES(?,?,?,?,?,?)
                """,order,wallet.id,amount,wallet.dailyBps,timestamp(due),LocalDate.ofInstant(due,ZoneOffset.UTC));
    }

    private List<Map<String,Object>> debts(VirtualWallet w) {
        return store.db.queryForList("""
                SELECT * FROM wallet_debts WHERE wallet_id=? AND (outstanding>0 OR interest>0)
                ORDER BY due_at,order_id
                """,w.id);
    }

    /** 在钱包行锁内推进 UTC 计息日，跨日重启不会漏计或重复计息。 */
    void accrue(VirtualWallet w) {
        LocalDate today=LocalDate.ofInstant(store.clock.instant(),ZoneOffset.UTC);
        for (var d:debts(w)) {
            LocalDate last=((java.sql.Date)d.get("charged_through")).toLocalDate();
            long days=today.toEpochDay()-last.toEpochDay();
            if (days<=0 || number(d,"outstanding")==0) continue;
            long fee=Math.multiplyExact(rate(number(d,"outstanding"),number(d,"rate_bps")),days);
            store.db.update("UPDATE wallet_debts SET charged_through=?,interest=interest+? WHERE order_id=?",
                    today,fee,d.get("order_id"));
            if (fee>0) store.record("INTEREST",fee,w.id,"PLATFORM",d.get("order_id")+"-"+today,null);
        }
    }

    Map<String,Object> view(VirtualWallet w) {
        var debts=debts(w);
        long interest=debts.stream().mapToLong(d->number(d,"interest")).sum();
        return fields("walletId",w.id,"currency","CNY","status",w.status(),
                "availableAmount",money(w.principal()+w.bonus()),"withdrawableAmount",money(w.principal()),
                "bonusBalance",money(w.bonus()),"frozenAmount",money(w.frozen()),"creditLimit",money(w.limit()),
                "creditUsed",money(w.used()),"interestDue",money(interest),"version",w.version,
                "nextDueAt",debts.isEmpty()?null:instant(debts.get(0),"due_at"));
    }

    long cancelDebt(VirtualWallet w,long order,long credit) {
        if (credit==0) return 0;
        long remaining=number(store.one("SELECT outstanding FROM wallet_debts WHERE order_id=?",order),"outstanding");
        long offset=Math.min(credit,remaining);
        w.repay(offset);
        store.db.update("UPDATE wallet_debts SET outstanding=outstanding-? WHERE order_id=?",offset,order);
        return credit-offset;
    }

    Object repay(VirtualWallet w,long amount) {
        accrue(w);
        var debts=debts(w);
        long interest=debts.stream().mapToLong(d->number(d,"interest")).sum();
        if (amount>interest+w.used()) throw BusinessException.conflict("无债务或还款超过应还金额");
        w.debit(amount,0);
        long left=amount;
        for (String column:List.of("interest","outstanding")) {
            for (var d:debts) {
                long paid=Math.min(left,number(d,column));
                if (paid==0) continue;
                store.db.update("UPDATE wallet_debts SET "+column+"="+column+"-? WHERE order_id=?",paid,d.get("order_id"));
                left-=paid;
            }
        }
        long principal=Math.max(0,amount-interest);
        w.repay(principal);
        store.save(w);
        String tx=store.record("REPAYMENT",amount,w.id,"PLATFORM",id(),null);
        return fields("transactionId",tx,"interestPaid",money(amount-principal),
                "principalPaid",money(principal),"wallet",view(store.lock(w.id)));
    }
}

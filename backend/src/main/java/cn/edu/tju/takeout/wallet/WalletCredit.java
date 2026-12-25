package cn.edu.tju.takeout.wallet;

import static cn.edu.tju.takeout.wallet.WalletData.*;
import cn.edu.tju.takeout.common.BusinessException;
import cn.edu.tju.takeout.common.PageRequest;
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
                INSERT INTO wallet_debts(order_id,wallet_id,outstanding,rate_bps,due_at,charged_through,original_principal)
                VALUES(?,?,?,?,?,?,?)
                """,order,wallet.id,amount,wallet.dailyBps,timestamp(due),LocalDate.ofInstant(due,ZoneOffset.UTC),amount);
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
            Object rawDate=d.get("charged_through");
            LocalDate last=rawDate instanceof LocalDate ld?ld:((java.sql.Date)rawDate).toLocalDate();
            long days=today.toEpochDay()-last.toEpochDay();
            if (days<=0 || number(d,"outstanding")==0) continue;
            long fee=Math.multiplyExact(rate(number(d,"outstanding"),number(d,"rate_bps")),days);
            store.db.update("UPDATE wallet_debts SET charged_through=?,interest=interest+? WHERE order_id=?",
                    today,fee,d.get("order_id"));
            if (fee>0) store.record("INTEREST",fee,w.id,"PLATFORM",d.get("order_id")+"-"+today,null);
        }
    }

    Object list(VirtualWallet w, PageRequest page) {
        Instant now = store.clock.instant();
        return store.page("wallet_debts WHERE wallet_id=?", "CASE WHEN outstanding>0 OR interest>0 THEN 0 ELSE 1 END, due_at, order_id",
                List.of(w.id), page, row -> describe(row,now));
    }

    Object detail(VirtualWallet w, long order) {
        var row = store.one("SELECT * FROM wallet_debts WHERE wallet_id=? AND order_id=?",w.id,order);
        return describe(row,store.clock.instant());
    }

    private Map<String,Object> describe(Map<String,Object> row, Instant now) {
        long principal = number(row,"outstanding");
        long interest = number(row,"interest");
        Instant due = instant(row,"due_at");
        String status = principal+interest == 0 ? "SETTLED" : now.isAfter(due) ? "OVERDUE" : "CURRENT";
        return fields("orderId",row.get("order_id"),"originalPrincipal",money(number(row,"original_principal")),
                "dueAt",due,"status",status,
                "outstandingPrincipal",money(principal),"interestDue",money(interest),
                "totalRepaymentAmount",money(principal+interest),"dailyInterestBps",row.get("rate_bps"),
                "creditIncrease",money(number(row,"reward_granted")));
    }

    Map<String,Object> view(VirtualWallet w) {
        var debts = debts(w);
        Instant now = store.clock.instant();
        long interest = 0;
        long overdue = 0;
        for (var debt : debts) {
            interest += number(debt,"interest");
            if (now.isAfter(instant(debt,"due_at"))) overdue += number(debt,"outstanding");
        }
        long reserve=store.risk.reserve(w);
        return fields("walletId",w.id,"currency","CNY","status",w.status(),
                "principalBalance",money(w.principal()),
                "availableAmount",money(Math.max(0,w.principal())+w.bonus()),
                "withdrawableAmount",money(Math.max(0,w.principal()-reserve)),
                "refundReserve",money(reserve),
                "bonusBalance",money(w.bonus()),"frozenAmount",money(w.frozen()),"creditLimit",money(w.limit()),
                "vip",w.vip,"graceDays",w.graceDays,"dailyInterestBps",w.dailyBps,
                "baseCreditLimit",money(w.baseLimit()),"creditReward",money(w.creditReward()),
                "availableCredit",money(w.availableCredit()),"overduePrincipal",money(overdue),
                "overdueAmount",money(overdue+interest),"unexpiredPrincipal",money(w.used()-overdue),
                "totalRepaymentAmount",money(w.used()+interest),
                "creditUsed",money(w.used()),"interestDue",money(interest),"version",w.version,
                "nextDueAt",debts.isEmpty()?null:instant(debts.get(0),"due_at"));
    }

    long cancelDebt(VirtualWallet w,long order,long credit) {
        if (credit==0) return 0;
        long remaining=number(store.one("SELECT outstanding FROM wallet_debts WHERE order_id=?",order),"outstanding");
        long offset=Math.min(credit,remaining);
        w.repay(offset);
        store.db.update("""
                UPDATE wallet_debts
                SET outstanding=outstanding-?,
                    original_principal=CASE WHEN original_principal>? THEN original_principal-? ELSE 0 END
                WHERE order_id=?
                """,offset,offset,offset,order);
        return credit-offset;
    }

    Object repay(VirtualWallet w,long amount) {
        accrue(w);
        var debts = debts(w);
        long interest = debts.stream().mapToLong(d -> number(d,"interest")).sum();
        if (amount > interest+w.used()) throw BusinessException.conflict("无债务或还款超过应还金额");
        w.debit(amount,0);
        long interestPaid = Math.min(amount,interest);
        long left = interestPaid;
        for (var debt : debts) {
            if (left == 0) break;
            long paid = Math.min(left,number(debt,"interest"));
            if (paid == 0) continue;
            store.db.update("UPDATE wallet_debts SET interest=interest-? WHERE order_id=?",paid,debt.get("order_id"));
            left -= paid;
        }

        long principalPaid = amount-interestPaid;
        long increase = 0;
        left = principalPaid;
        Instant now = store.clock.instant();
        for (var debt : debts) {
            if (left == 0) break;
            long outstanding = number(debt,"outstanding");
            long paid = Math.min(left,outstanding);
            if (paid == 0) continue;
            long reward = 0;
            // 只有实际还款结清本金才触发奖励。按原透支本金计，退款冲销本身不触发奖励。
            if (paid == outstanding && now.isBefore(instant(debt,"due_at"))) {
                reward = w.rewardEarlySettlement(number(debt,"original_principal"));
            }
            store.db.update("""
                    UPDATE wallet_debts SET outstanding=outstanding-?,reward_granted=?
                    WHERE order_id=?
                    """,paid,reward,debt.get("order_id"));
            increase += reward;
            left -= paid;
        }
        if (left != 0) throw new IllegalStateException("授信本金与债务明细不一致");
        w.repay(principalPaid);
        store.save(w);
        String tx = store.record("REPAYMENT",amount,w.id,"PLATFORM",id(),null);
        store.postPrincipal(w.id,tx,-amount);
        return fields("transactionId",tx,"interestPaid",money(interestPaid),"principalPaid",money(principalPaid),
                "creditIncrease",money(increase),"wallet",view(store.lock(w.id)));
    }
}

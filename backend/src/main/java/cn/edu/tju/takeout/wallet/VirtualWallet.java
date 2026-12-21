package cn.edu.tju.takeout.wallet;

import static cn.edu.tju.takeout.wallet.WalletData.*;
import cn.edu.tju.takeout.common.BusinessException;
import java.util.Map;

/** 金额均为分。调用方在钱包行锁内装载，提交前一次性保存。 */
public final class VirtualWallet {
    final String id;
    final long version;
    private final String status;
    private final long baseLimit;
    private long creditReward;
    final boolean vip;
    final int graceDays;
    final int dailyBps;
    private final boolean merchant;
    private long principal;
    private long bonus;
    private long frozen;
    private long used;

    VirtualWallet(Map<String,Object> row) {
        id = (String) row.get("id");
        version = number(row,"version");
        status = (String) row.get("status");
        merchant = "MERCHANT".equals(row.get("owner_type"));
        principal = number(row,"principal");
        bonus = number(row,"bonus");
        frozen = number(row,"frozen");
        creditReward = number(row,"credit_reward");
        baseLimit = number(row,"credit_limit") - creditReward;
        used = number(row,"used_credit");
        vip = (boolean) row.get("vip");
        graceDays = (int) number(row,"grace_days");
        dailyBps = (int) number(row,"daily_bps");
    }

    boolean merchant() { return merchant; }
    long principal() { return principal; }
    long bonus() { return bonus; }
    long frozen() { return frozen; }
    long used() { return used; }
    long limit() { return baseLimit + creditReward; }
    long baseLimit() { return baseLimit; }
    long creditReward() { return creditReward; }
    long availableCredit() {
        return vip && "ACTIVE".equals(status) ? limit()-used : 0;
    }

    // 额度奖励不是现金。以分向下取整，避免小额订单靠舍入反复提额。
    static long rewardCap(long base) {
        return Math.min(base / 5, 9_999_999_999L - base);
    }

    long rewardEarlySettlement(long repaidPrincipal) {
        if (!vip || repaidPrincipal <= 0) return 0;
        long room = Math.max(0, rewardCap(baseLimit) - creditReward);
        long increase = Math.min(repaidPrincipal / 20, room);
        creditReward += increase;
        return increase;
    }
    String status() { return status; }

    void requireActive() {
        if (!"ACTIVE".equals(status)) throw conflict("WALLET_RESTRICTED","钱包受限");
    }

    void validateLimit(long next) {
        if (next < used) throw BusinessException.conflict("授信额度不能低于已用额度");
    }

    void checkClose() {
        if (principal != 0 || frozen != 0 || used != 0)
            throw BusinessException.conflict("请先清算钱包余额、冻结款和欠款");
    }

    void credit(long cash, long reward) {
        if (cash < 0 || reward < 0) throw invalid("入账金额");
        principal = Math.addExact(principal,cash);
        bonus = Math.addExact(bonus,reward);
    }

    // 只有已解冻订单的商家退款允许产生负本金。后续入账自然抵减欠款。
    void refundSettledOrder(long amount) {
        if (!merchant || amount <= 0) throw BusinessException.conflict("商家退款扣款无效");
        principal = Math.subtractExact(principal,amount);
    }

    void debit(long cash, long reward) {
        if (cash < 0 || reward < 0) throw invalid("扣款金额");
        if (cash > principal || reward > bonus) throw insufficient();
        principal -= cash;
        bonus -= reward;
    }

    record Split(long cash, long reward, long credit) {}

    // 对积分抵扣后的应付金额按分向下取整，避免小额订单突破上限。
    static long bonusLimit(long payable) {
        return Math.multiplyExact(payable, 45L) / 100;
    }

    Split purchase(long amount) {
        requireActive();
        if (amount <= 0) throw invalid("支付金额");
        long limit = bonusLimit(amount);
        long reward = bonus >= limit ? limit : 0;
        long cash = Math.min(amount-reward,principal);
        long credit = amount-reward-cash;
        if (credit > availableCredit()) throw insufficient();
        debit(cash,reward);
        used += credit;
        return new Split(cash,reward,credit);
    }

    void repay(long amount) {
        if (amount < 0 || amount > used) throw BusinessException.conflict("还款本金不合法");
        used -= amount;
    }

    void freeze(long amount) {
        if (amount < 0) throw invalid("冻结金额");
        frozen = Math.addExact(frozen,amount);
    }

    void unfreeze(long amount) {
        if (amount < 0 || frozen < amount) throw new IllegalStateException("冻结余额不平");
        frozen -= amount;
    }
}

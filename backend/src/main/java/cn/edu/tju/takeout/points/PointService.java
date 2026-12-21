package cn.edu.tju.takeout.points;

import cn.edu.tju.takeout.common.BusinessException;
import cn.edu.tju.takeout.common.PageRequest;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PointService {
    private static final Set<String> TYPES = Set.of("EARN","SPEND","EXPIRE","RETURN","REVOKE","OFFSET");
    private final PointMapper ledger;
    private final PointRuleRepository rules;
    private final Clock clock;

    PointService(PointMapper ledger, PointRuleRepository rules, Clock clock) {
        this.ledger = ledger;
        this.rules = rules;
        this.clock = clock;
    }

    public record Summary(long availablePoints, long pendingOffsetPoints, long expiringPoints, Instant nextExpiryAt) {}
    public record Discount(long pointsToUse, BigDecimal pointsDiscount, long ruleId, int ruleVersion) {}

    public Summary summary(long user) {
        Instant now = clock.instant();
        return new Summary(ledger.balance(user, now), ledger.pending(user),
                ledger.expiring(user, now, now.plus(30, ChronoUnit.DAYS)), ledger.nextExpiry(user, now));
    }

    public Map<String,Object> lots(long user, PageRequest page) {
        return page.result(ledger.lots(user, page.size(), page.offset()), ledger.countLots(user));
    }

    public Map<String,Object> entries(long user, String type, Instant from, Instant to, PageRequest page) {
        if ((type != null && !TYPES.contains(type)) || (from != null && to != null && !from.isBefore(to))) {
            throw BusinessException.validation("积分流水类型或时间范围无效");
        }
        return page.result(ledger.entries(user, type, from, to, page.size(), page.offset()),
                ledger.countEntries(user, type, from, to));
    }

    void lock(long user) {
        if (ledger.lockUser(user) == null) throw BusinessException.notFound("顾客不存在");
        ledger.ensureAccount(user);
    }

    private void checkBusiness(String business) {
        if (business == null || business.isBlank() || business.length() > 128) {
            throw BusinessException.validation("积分业务编号无效");
        }
    }

    /** 仅供可信业务事件调用，业务号包含渠道前缀，重试使用同一编号。 */
    @Transactional
    public long grant(long user, String business, PointRule.Channel channel, Instant occurredAt, BigDecimal paid) {
        checkBusiness(business);
        if (channel == null || channel == PointRule.Channel.ORDER_CHECKOUT || occurredAt == null
                || occurredAt.isAfter(clock.instant()) || (channel == PointRule.Channel.ORDER_COMPLETED
                && (paid == null || paid.signum() < 0))) {
            throw BusinessException.validation("积分来源或实付金额无效");
        }
        lock(user);
        var prior = ledger.existing(user, "EARN", business);
        if (prior != null) return prior.delta();
        var rule = rules.active(channel, occurredAt).orElse(null);
        if (rule == null) return 0;
        long points = rule.reward(paid);
        Instant expires = occurredAt.plus(rule.config().validDays(), ChronoUnit.DAYS);
        Instant now = clock.instant();
        if (points == 0 || !expires.isAfter(now)) return 0;
        long nextBalance;
        try {
            nextBalance = Math.addExact(ledger.balance(user, now), points);
        } catch (ArithmeticException ex) {
            throw BusinessException.validation("积分余额超出上限");
        }
        long entry = ledger.nextId();
        ledger.entry(entry, user, "EARN", points, nextBalance,
                business, rule.ruleId(), rule.version(), now);
        ledger.grant(ledger.nextId(), user, entry, points, expires);
        return points;
    }

    public Discount previewDiscount(long user, BigDecimal amount, long points) {
        return quote(user, amount, points, clock.instant());
    }

    private Discount quote(long user, BigDecimal amount, long points, Instant now) {
        if (amount == null || amount.signum() <= 0 || points < 0) {
            throw BusinessException.validation("订单金额或积分无效");
        }
        if (points == 0) return new Discount(0, BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY), 0, 0);
        var rule = rules.active(PointRule.Channel.ORDER_CHECKOUT, now).orElseThrow(() ->
                new BusinessException(HttpStatus.SERVICE_UNAVAILABLE, "SERVICE_UNAVAILABLE", "暂无抵扣规则"));
        BigDecimal discount = rule.discount(amount, points);
        if (ledger.balance(user, now) < points) throw insufficient();
        return new Discount(points, discount, rule.ruleId(), rule.version());
    }

    /** 由结算服务在支付事务内调用，报价由服务端保存。返回扣减流水 ID，未使用积分返回 0。 */
    @Transactional
    public long spend(long user, String business, BigDecimal amount, Discount expected) {
        checkBusiness(business);
        if (expected == null) throw BusinessException.validation("缺少抵扣报价");
        lock(user);
        var prior = ledger.existing(user, "SPEND", business);
        if (prior != null) {
            if (-prior.delta() != expected.pointsToUse()) throw BusinessException.conflict("订单已使用不同积分支付");
            return prior.id();
        }
        Instant now = clock.instant();
        Discount actual;
        try {
            actual = quote(user, amount, expected.pointsToUse(), now);
        } catch (BusinessException ex) {
            if ("SERVICE_UNAVAILABLE".equals(ex.code())) {
                throw new BusinessException(HttpStatus.CONFLICT, "QUOTE_EXPIRED", "抵扣规则已变化，请重新结算");
            }
            throw ex;
        }
        if (!actual.equals(expected)) {
            throw new BusinessException(HttpStatus.CONFLICT, "QUOTE_EXPIRED", "抵扣规则已变化，请重新结算");
        }
        return allocate(user, business, actual, now, actual.ruleId(), actual.ruleVersion());
    }

    @Transactional
    public long redeemProduct(long user, long order, long points) {
        if (order <= 0) throw BusinessException.validation("兑换订单编号无效");
        if (points <= 0) throw BusinessException.validation("兑换积分必须为正数");
        lock(user);
        String business = "pay:" + order;
        var prior = ledger.existing(user, "SPEND", business);
        if (prior != null) {
            if (-prior.delta() != points) throw BusinessException.conflict("兑换订单已使用不同积分");
            return prior.id();
        }
        Instant now = clock.instant();
        if (ledger.balance(user, now) < points) throw insufficient();
        return allocate(user, business, new Discount(points, BigDecimal.valueOf(points, 2), 0, 0),
                now, null, null);
    }

    private long allocate(long user, String business, Discount actual, Instant now, Long rule, Integer version) {
        long left = actual.pointsToUse();
        if (left == 0) return 0;
        long entry = ledger.nextId();
        ledger.entry(entry, user, "SPEND", -left, ledger.balance(user, now)-left, business,
                rule, version, now);
        BigDecimal allocated = BigDecimal.ZERO;
        for (var lot : ledger.lockLots(user)) {
            if (!lot.expiresAt().isAfter(now)) continue;
            long used = Math.min(left, lot.remainingPoints());
            if (ledger.deduct(lot.id(), used) != 1) throw insufficient();
            left -= used;
            // 按累计比例分摊到分，最后一个批次自动补齐差额。
            BigDecimal cumulative = PointAmounts.share(actual.pointsDiscount(),
                    actual.pointsToUse() - left, actual.pointsToUse());
            ledger.allocate(entry, lot.id(), used, cumulative.subtract(allocated));
            allocated = cumulative;
            if (left == 0) return entry;
        }
        throw insufficient();
    }

    private BusinessException insufficient() {
        return new BusinessException(HttpStatus.CONFLICT, "INSUFFICIENT_POINTS", "可用积分不足");
    }

    @Transactional
    public void expire(long user) {
        lock(user);
        Instant now = clock.instant();
        long balance = ledger.balance(user, now);
        for (var lot : ledger.lockLots(user)) {
            if (lot.expiresAt().isAfter(now)) break;
            if (ledger.deduct(lot.id(), lot.remainingPoints()) != 1) throw insufficient();
            ledger.entry(ledger.nextId(), user, "EXPIRE", -lot.remainingPoints(), balance,
                    "lot:" + lot.id(), null, null, now);
        }
    }
}

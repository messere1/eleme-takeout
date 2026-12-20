package cn.edu.tju.takeout.points;

import cn.edu.tju.takeout.common.BusinessException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 仅由结算服务调用。所有积分写入与钱包退款共用调用者事务和同一用户锁。 */
@Service
public class PointRefundService {
    public record RefundContext(long userId, long orderId, long refundId, BigDecimal paid, BigDecimal amount) {}
    public record Adjustment(long pointsReturned, long pointsRevoked, BigDecimal rewardRecoveredAmount,
                             BigDecimal recoveryCredit, BigDecimal walletRefundedAmount) {}

    private final PointService points;
    private final PointMapper ledger;
    private final PointSettlementMapper data;
    public record FullyAdjusted(long orderId) {}
    private final ApplicationEventPublisher events;
    private final Clock clock;

    PointRefundService(PointService points, PointMapper ledger, PointSettlementMapper data, Clock clock,
                       ApplicationEventPublisher events) {
        this.events = events;
        this.points = points;
        this.ledger = ledger;
        this.data = data;
        this.clock = clock;
    }

    @Transactional
    public Adjustment adjustForRefund(RefundContext context) {
        if (context == null || context.userId <= 0 || context.orderId <= 0 || context.refundId <= 0) {
            throw BusinessException.validation("退款标识无效");
        }
        long user = context.userId;
        long order = context.orderId;
        BigDecimal paid = PointAmounts.money(context.paid);
        BigDecimal amount = PointAmounts.money(context.amount);
        points.lock(user);
        var prior = data.receipt(context.refundId);
        if (prior != null) {
            if (prior.userId() != user || prior.orderId() != order || !prior.paid().equals(paid)
                    || !prior.amount().equals(amount)) throw BusinessException.conflict("退款编号与原请求不符");
            return result(prior);
        }
        var event = data.event(order);
        if (data.mismatches(order, user, paid) != 0
                || (event != null && (event.userId() != user || !paid.equals(event.paid())))) {
            throw BusinessException.conflict("订单实付快照不一致");
        }
        BigDecimal before = data.total(order);
        BigDecimal after = before.add(amount);
        if (after.compareTo(paid) > 0) throw BusinessException.conflict("累计退款超过原实付");
        Instant now = clock.instant();
        String key = "refund:" + context.refundId;
        var returned = restore(user, order, paid, before, after, key, now);
        var revoked = revoke(user, order, paid, before, after, key, now);
        if (revoked.money.compareTo(amount) > 0) {
            throw BusinessException.conflict("优惠扣回超过本次退款，请人工复核");
        }
        var receipt = new PointSettlementMapper.Receipt(context.refundId, order, user, paid, amount,
                returned.points, revoked.points, revoked.money, returned.money);
        data.save(receipt, now);
        if (after.compareTo(paid) == 0) events.publishEvent(new FullyAdjusted(order));
        return result(receipt);
    }

    private Adjustment result(PointSettlementMapper.Receipt r) {
        return new Adjustment(r.returned(), r.revoked(), r.recovered(), r.credit(),
                r.amount().subtract(r.recovered()));
    }

    private record Change(long points, BigDecimal money) {}
    private static final Change NONE = new Change(0, BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY));

    private Change restore(long user, long order, BigDecimal paid, BigDecimal before, BigDecimal after,
                           String key, Instant now) {
        var spend = ledger.existing(user, "SPEND", "pay:" + order);
        if (spend == null) return NONE;
        long used = -spend.delta();
        long left = PointAmounts.proportion(used, after, paid) - PointAmounts.proportion(used, before, paid);
        long restored = 0;
        BigDecimal credit = NONE.money;
        for (var a : data.spent(spend.id())) {
            if (left == 0) break;
            long take = Math.min(left, a.usedPoints() - a.returnedPoints());
            if (take == 0) continue;
            // 同一分配中，扣回从头计，返还从尾计。重叠部分补回已扣现金，不再发积分。
            long end = a.usedPoints() - a.returnedPoints();
            long high = Math.min(end, a.recoveredPoints());
            long low = Math.min(end - take, a.recoveredPoints());
            if (high > low) {
                credit = credit.add(PointAmounts.share(a.discountAmount(), high, a.usedPoints()))
                        .subtract(PointAmounts.share(a.discountAmount(), low, a.usedPoints()));
            }
            long available = take - (high - low);
            if (available > 0 && a.expiresAt().isAfter(now)) {
                data.restore(a.lotId(), available);
                restored += available;
            }
            data.markReturned(spend.id(), a.lotId(), take);
            left -= take;
        }
        if (left != 0) throw BusinessException.conflict("原积分抵扣分配不完整");
        if (restored > 0) {
            ledger.entry(ledger.nextId(), user, "RETURN", restored, ledger.balance(user, now),
                    key, null, null, now);
        }
        return new Change(restored, credit);
    }

    // 事件晚于退款时，和发放处在同一事务，未消费的奖励不会对外短暂可用。
    Change revoke(long user, long order, BigDecimal paid, BigDecimal before, BigDecimal after,
                  String key, Instant now) {
        var earn = ledger.existing(user, "EARN", "order:" + order);
        if (earn == null) return NONE;
        var lot = data.reward(earn.id());
        long target = PointAmounts.proportion(earn.delta(), after, paid);
        long left = target - PointAmounts.proportion(earn.delta(), before, paid);
        if (left == 0) return NONE;
        var allocations = data.consumed(lot.id());
        long removed = 0;
        if (lot.expiresAt().isAfter(now)) {
            removed = Math.min(left, lot.remainingPoints());
            if (removed > 0) {
                if (ledger.deduct(lot.id(), removed) != 1) throw BusinessException.conflict("积分余量变化");
                ledger.entry(ledger.nextId(), user, "REVOKE", -removed, ledger.balance(user, now),
                        key, null, null, now);
                left -= removed;
            }
        } else {
            // 自然过期的未用积分不扣钱，只有仍在其他订单中享受的优惠可扣回。
            long outstanding = allocations.stream().mapToLong(this::outstanding).sum();
            left = Math.max(0, target - earn.delta() + outstanding);
        }
        BigDecimal recovered = NONE.money;
        for (var a : allocations) {
            if (left == 0) break;
            long take = Math.min(left, outstanding(a));
            if (take == 0) continue;
            if (a.discountAmount() == null) throw BusinessException.conflict("历史抵扣缺少金额快照，请人工复核");
            long count = a.recoveredPoints() + take;
            BigDecimal total = PointAmounts.share(a.discountAmount(), count, a.usedPoints());
            recovered = recovered.add(total.subtract(a.recoveredAmount()));
            data.recover(a.spendEntryId(), lot.id(), count, total);
            left -= take;
        }
        if (left != 0) throw BusinessException.conflict("奖励消费记录不完整");
        return new Change(removed, recovered);
    }

    private long outstanding(PointSettlementMapper.Allocation a) {
        return Math.max(0, a.usedPoints() - a.returnedPoints() - a.recoveredPoints());
    }
}

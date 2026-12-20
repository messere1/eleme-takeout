package cn.edu.tju.takeout.points;

import cn.edu.tju.takeout.common.BusinessException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PointRewardService {
    private final PointSettlementMapper data;
    private final PointService points;
    private final PointRefundService refunds;
    private final Clock clock;

    PointRewardService(PointSettlementMapper data, PointService points, PointRefundService refunds, Clock clock) {
        this.data = data;
        this.points = points;
        this.refunds = refunds;
        this.clock = clock;
    }

    /** 确认收货事务内调用，orderId 同时作为事件唯一编号。 */
    @Transactional
    public long append(long user, long order, BigDecimal originalPaid, Instant completedAt) {
        if (user <= 0 || order <= 0 || completedAt == null || completedAt.isAfter(clock.instant())) {
            throw BusinessException.validation("订单完成事件无效");
        }
        BigDecimal paid = PointAmounts.money(originalPaid);
        Instant at = completedAt.truncatedTo(ChronoUnit.MICROS);
        points.lock(user);
        var prior = data.event(order);
        if (data.mismatches(order, user, paid) != 0 || (prior != null && (prior.userId() != user
                || !prior.paid().equals(paid) || !prior.occurredAt().equals(at)))) {
            throw BusinessException.conflict("订单奖励事件快照不一致");
        }
        if (prior == null) data.enqueue(order, user, paid, at);
        return order;
    }

    @Transactional
    public void process(long order) {
        var event = data.event(order);
        if (event == null || !"PENDING".equals(event.state())) return;
        long user = event.userId();
        points.lock(user);
        // 扫描后可能已有其他消费者完成发放或安排了退避重试。
        if (data.lockDue(order, clock.instant()) == null) return;
        BigDecimal refunded = data.total(order);
        if (refunded.compareTo(event.paid()) < 0) {
            long granted = points.grant(user, "order:" + order, PointRule.Channel.ORDER_COMPLETED,
                    event.occurredAt(), event.paid());
            if (granted > 0 && refunded.signum() > 0) {
                refunds.revoke(user, order, event.paid(), BigDecimal.ZERO, refunded,
                        "early-refunds:" + order, clock.instant());
            }
        }
        data.done(order);
    }
}

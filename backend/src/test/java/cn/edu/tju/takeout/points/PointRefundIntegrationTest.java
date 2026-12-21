package cn.edu.tju.takeout.points;

import static org.assertj.core.api.Assertions.*;

import cn.edu.tju.takeout.common.BusinessException;
import java.math.BigDecimal;
import java.time.Clock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class PointRefundIntegrationTest {
    private static final long USER = 900002;
    @Autowired PointService points;
    @Autowired PointRewardService rewards;
    @Autowired PointRefundService refunds;
    @Autowired PointRewardTask task;
    @Autowired PointSettlementMapper events;
    @Autowired JdbcTemplate db;
    @Autowired Clock clock;

    @BeforeEach
    void account() {
        db.update("INSERT INTO users(id,username,phone,password_hash,nickname,created_at) "
                + "VALUES(900002,'refund_test','13900009998','test','test',CURRENT_TIMESTAMP)");
    }

    private PointRefundService.Adjustment refund(long order, long id, String paid, String amount) {
        return refunds.adjustForRefund(new PointRefundService.RefundContext(USER, order, id,
                new BigDecimal(paid), new BigDecimal(amount)));
    }

    private void earn(long order, int amount) {
        rewards.append(USER, order, BigDecimal.valueOf(amount), clock.instant());
        task.dispatch();
        rewards.process(order);
    }

    private void spend(long order, int count) {
        var amount = BigDecimal.valueOf(100);
        points.spend(USER, "pay:" + order, amount, points.previewDiscount(USER, amount, count));
    }

    @Test
    void returnsOriginalSpendAndRecoversConsumedRewardsInSameRefund() {
        earn(20, 1000);
        var amount = BigDecimal.valueOf(110);
        points.spend(USER, "pay:21", amount, points.previewDiscount(USER, amount, 1000));
        earn(21, 100);
        spend(22, 60);
        var adjustment = refund(21, 23, "100", "100");
        assertThat(adjustment.pointsReturned()).isEqualTo(1000);
        assertThat(adjustment.pointsRevoked()).isEqualTo(40);
        assertThat(adjustment.rewardRecoveredAmount()).isEqualByComparingTo("0.60");
        assertThat(adjustment.walletRefundedAmount()).isEqualByComparingTo("99.40");
        assertThat(points.summary(USER).availablePoints()).isEqualTo(1000);
    }

    @Test
    void recoversOnlyUsedBenefitAndCreditsLaterLinkedRefund() {
        earn(1, 100);
        spend(2, 60);
        var first = refund(1, 10, "100", "100");
        assertThat(first.pointsRevoked()).isEqualTo(40);
        assertThat(first.walletRefundedAmount()).isEqualByComparingTo("99.40");
        assertThat(refund(1, 10, "100", "100")).isEqualTo(first);
        assertThatThrownBy(() -> refund(1, 10, "100", "50")).isInstanceOf(BusinessException.class);
        var linked = refund(2, 11, "99.40", "99.40");
        assertThat(linked.recoveryCredit()).isEqualByComparingTo("0.60");
        assertThat(linked.pointsReturned()).isZero();
        assertThat(points.summary(USER).availablePoints()).isZero();
    }

    @Test
    void refundBeforeEventAndCumulativeRounding() {
        refund(3, 12, "10.50", "3.50");
        rewards.append(USER, 3, new BigDecimal("10.50"), clock.instant());
        rewards.process(3);
        rewards.process(3);
        assertThat(points.summary(USER).availablePoints()).isEqualTo(7);
        assertThat(refund(3, 13, "10.50", "3.50").pointsRevoked()).isEqualTo(3);
        assertThat(refund(3, 14, "10.50", "3.50").pointsRevoked()).isEqualTo(4);
        assertThat(points.summary(USER).availablePoints()).isZero();
        assertThatThrownBy(() -> refund(3, 15, "10.50", "0.01")).isInstanceOf(BusinessException.class);
    }

    @Test
    void returnsOriginalBatchesAndDoesNotRepricePastSpend() {
        earn(4, 40);
        earn(5, 60);
        spend(6, 100);
        db.update("UPDATE point_rules SET points_per_yuan=200 WHERE rule_id=2");
        assertThat(refund(6, 16, "99", "49.50").pointsReturned()).isEqualTo(50);
        assertThat(refund(5, 17, "60", "60").rewardRecoveredAmount()).isEqualByComparingTo("0.50");
        assertThat(points.summary(USER).availablePoints()).isEqualTo(40);
    }

    @Test
    void staleDispatchCannotBypassBackoffOrRetryLimit() {
        rewards.append(USER, 31, BigDecimal.TEN, clock.instant());
        db.update("UPDATE point_reward_events SET attempts=1,next_attempt=CURRENT_TIMESTAMP + INTERVAL '1' HOUR "
                + "WHERE order_id=31");
        rewards.process(31);
        assertThat(points.summary(USER).availablePoints()).isZero();
        db.update("UPDATE point_reward_events SET next_attempt=CURRENT_TIMESTAMP - INTERVAL '1' SECOND "
                + "WHERE order_id=31");
        task.dispatch();
        task.dispatch();
        assertThat(points.summary(USER).availablePoints()).isEqualTo(10);

        rewards.append(USER, 32, BigDecimal.TEN, clock.instant());
        db.update("UPDATE point_reward_events SET attempts=4 WHERE order_id=32");
        events.retry(32, 4, clock.instant());
        assertThat(events.event(32).state()).isEqualTo("FAILED");
        rewards.process(32);
        assertThat(points.summary(USER).availablePoints()).isEqualTo(10);
    }

    @Test
    void expiredUnusedPointsHaveNoCashValue() {
        earn(7, 100);
        spend(8, 30);
        db.update("UPDATE point_lots SET expires_at=CURRENT_TIMESTAMP - INTERVAL '1' DAY WHERE user_id=?", USER);
        points.expire(USER);
        assertThat(refund(8, 18, "99.70", "99.70").pointsReturned()).isZero();
        assertThat(refund(7, 19, "100", "100").rewardRecoveredAmount()).isEqualByComparingTo("0.00");
    }
}

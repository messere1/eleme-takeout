package cn.edu.tju.takeout.points;

import java.time.Clock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
class PointRewardTask {
    private static final Logger LOG = LoggerFactory.getLogger(PointRewardTask.class);
    private final PointSettlementMapper data;
    private final PointRewardService rewards;
    private final Clock clock;

    PointRewardTask(PointSettlementMapper data, PointRewardService rewards, Clock clock) {
        this.data = data;
        this.rewards = rewards;
        this.clock = clock;
    }

    @Scheduled(fixedDelay = 1000)
    public void dispatch() {
        for (long order : data.due(clock.instant())) {
            var event = data.event(order);
            try {
                rewards.process(order);
            } catch (RuntimeException failure) {
                // 消费事务已回滚，在独立写入中记录退避时间。
                data.retry(order, event.attempts(), clock.instant().plusSeconds(5L << event.attempts()));
                LOG.warn("积分发放失败 orderId={} attempt={}", order, event.attempts()+1, failure);
            }
        }
    }
}

package cn.edu.tju.takeout.points;

import java.time.Clock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
class PointExpiryTask {
    private final PointMapper ledger;
    private final PointService points;
    private final Clock clock;

    PointExpiryTask(PointMapper ledger, PointService points, Clock clock) {
        this.ledger = ledger;
        this.points = points;
        this.clock = clock;
    }

    @Scheduled(fixedDelay = 60000)
    public void expire() {
        for (long user : ledger.expiredUsers(clock.instant())) points.expire(user);
    }
}

package cn.edu.tju.takeout.monitor;

import java.time.Clock;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "monitor.jobs.enabled", matchIfMissing = true)
class MonitorJob {
    private final AlertService alerts;
    private final ApiMetrics metrics;
    private final Clock clock;
    private volatile long cursor;

    MonitorJob(AlertService alerts, ApiMetrics metrics, Clock clock) {
        this.alerts = alerts;
        this.metrics = metrics;
        this.clock = clock;
        cursor = clock.instant().getEpochSecond();
    }

    @Scheduled(fixedDelay = 1000)
    synchronized void tick() {
        long now = clock.instant().getEpochSecond();
        metrics.expire(now);
        if (now > cursor) {
            alerts.evaluate(Math.max(cursor, now - 86400), now);
            cursor = now;
        }
        alerts.deliver(now);
    }
}

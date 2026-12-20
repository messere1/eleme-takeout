package cn.edu.tju.takeout.monitor;

import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

public interface AlertChannel {
    void send(AlertService.Event event) throws Exception;
}

@Component("LOG")
class LogChannel implements AlertChannel {
    public void send(AlertService.Event event) {
        LoggerFactory.getLogger(LogChannel.class).warn("API alert {} {} {} {}={} > {} at {}",
                event.eventId(), event.method(), event.route(), event.metric(),
                event.observedValue(), event.threshold(), event.triggeredAt());
    }
}

package cn.edu.tju.takeout.monitor;

import org.springframework.stereotype.Component;

public interface AlertMetric {
    long value(long requests, long clientErrors, long serverErrors);
}

@Component("TPS")
class TpsMetric implements AlertMetric {
    public long value(long requests, long clientErrors, long serverErrors) {
        return requests;
    }
}

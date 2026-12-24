package cn.edu.tju.takeout.map;

import cn.edu.tju.takeout.map.MapDtos.OrderTrackingView;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * 订单配送实时定位 SSE 广播中心（单机内存维护，断连自动清理）。
 */
@Component
public class MapTrackingHub {
    private static final long SSE_TIMEOUT_MS = 180_000L;
    private final ConcurrentHashMap<Long, CopyOnWriteArrayList<SseEmitter>> channels = new ConcurrentHashMap<>();

    public SseEmitter subscribe(long orderId, OrderTrackingView initialSnapshot) {
        SseEmitter emitter = new SseEmitter(SSE_TIMEOUT_MS);
        CopyOnWriteArrayList<SseEmitter> list = channels.computeIfAbsent(orderId, k -> new CopyOnWriteArrayList<>());
        list.add(emitter);
        Runnable cleanup = () -> remove(orderId, emitter);
        emitter.onCompletion(cleanup);
        emitter.onTimeout(cleanup);
        emitter.onError(ex -> cleanup.run());
        try {
            emitter.send(SseEmitter.event()
                    .name("tracking")
                    .data(initialSnapshot, MediaType.APPLICATION_JSON));
        } catch (IOException ex) {
            remove(orderId, emitter);
            emitter.completeWithError(ex);
        }
        return emitter;
    }

    public void publish(long orderId, OrderTrackingView snapshot) {
        List<SseEmitter> list = channels.get(orderId);
        if (list == null || list.isEmpty()) {
            return;
        }
        for (SseEmitter emitter : list) {
            try {
                emitter.send(SseEmitter.event()
                        .name("tracking")
                        .data(snapshot, MediaType.APPLICATION_JSON));
            } catch (IOException | IllegalStateException ex) {
                remove(orderId, emitter);
            }
        }
    }

    public int subscriberCount(long orderId) {
        List<SseEmitter> list = channels.get(orderId);
        return list == null ? 0 : list.size();
    }

    private void remove(long orderId, SseEmitter emitter) {
        channels.computeIfPresent(orderId, (k, list) -> {
            list.remove(emitter);
            return list.isEmpty() ? null : list;
        });
    }
}

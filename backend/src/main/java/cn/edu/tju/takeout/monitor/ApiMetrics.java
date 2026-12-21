package cn.edu.tju.takeout.monitor;

import cn.edu.tju.takeout.common.BusinessException;
import cn.edu.tju.takeout.common.PageRequest;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.annotation.Order;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

@Component
@Order(-200)
public class ApiMetrics extends OncePerRequestFilter {
    record Route(String method, String route) {}
    record Counts(long total, long client, long server) {
        static final Counts ZERO = new Counts(0, 0, 0);
        Counts plus(Counts other) {
            return new Counts(total + other.total, client + other.client, server + other.server);
        }
    }
    record Bucket(String method, String route, Instant bucketStart, int bucketSeconds,
                  long requestCount, long clientErrorCount, long serverErrorCount,
                  double avgTps, long peakTps) {}

    private final Clock clock;
    private final Map<Route, ConcurrentNavigableMap<Long, Counts>> samples = new LinkedHashMap<>();

    public ApiMetrics(Clock clock, @Qualifier("requestMappingHandlerMapping") RequestMappingHandlerMapping mapping) {
        this.clock = clock;
        Set<Route> routes = new TreeSet<>(Comparator.comparing(Route::method).thenComparing(Route::route));
        mapping.getHandlerMethods().keySet().forEach(info -> info.getPatternValues().stream()
                .filter(path -> path.startsWith("/api/v1/") || path.startsWith("/api/v2/"))
                .filter(path -> !path.startsWith("/api/v2/admin/api-"))
                .forEach(path -> info.getMethodsCondition().getMethods()
                        .forEach(method -> routes.add(new Route(method.name(), path)))));
        routes.forEach(route -> samples.put(route, new ConcurrentSkipListMap<>()));
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response,
                                    @NonNull FilterChain chain)
            throws ServletException, IOException {
        int status = 500;
        try {
            chain.doFilter(request, response);
            status = response.getStatus();
        } finally {
            Object pattern = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
            if (pattern instanceof String path && status >= 200 && status / 100 != 3) {
                try {
                    record(new Route(request.getMethod(), path), clock.instant().getEpochSecond(), status);
                } catch (RuntimeException ex) {
                    logger.warn("接口采样失败", ex);
                }
            }
        }
    }

    void record(Route key, long second, int status) {
        var series = samples.get(key);
        if (series != null) {
            series.merge(second, new Counts(1, status / 100 == 4 ? 1 : 0, status / 100 == 5 ? 1 : 0), Counts::plus);
        }
    }

    void expire(long now) {
        samples.values().forEach(series -> series.headMap(now - 86400).clear());
    }

    Set<Route> routes() {
        return Collections.unmodifiableSet(samples.keySet());
    }

    record Live(Instant end, long[] tps, long requests, long clientErrors, long serverErrors) {}

    Live live() {
        long end = clock.instant().getEpochSecond();
        long[] tps = new long[60];
        long start = end - tps.length;
        Counts sum = Counts.ZERO;
        for (Route key : routes()) {
            for (var sample : range(key, start, end).entrySet()) {
                tps[(int) (sample.getKey() - start)] += sample.getValue().total();
                sum = sum.plus(sample.getValue());
            }
        }
        return new Live(Instant.ofEpochSecond(end), tps, sum.total(), sum.client(), sum.server());
    }

    boolean registered(String method, String route) {
        return samples.containsKey(new Route(method, route));
    }

    NavigableMap<Long, Counts> range(Route key, long start, long end) {
        var series = samples.get(key);
        return series == null || start >= end ? Collections.emptyNavigableMap() : series.subMap(start, end);
    }

    static long[] window(Instant from, Instant to, Clock clock) {
        Instant end = to == null ? clock.instant() : to;
        Instant start = from == null ? end.minusSeconds(900) : from;
        if (!start.isBefore(end) || Duration.between(start, end).compareTo(Duration.ofDays(1)) > 0) {
            throw BusinessException.validation("时间范围须大于零且不超过 24 小时");
        }
        return new long[]{start.getEpochSecond(), end.getEpochSecond() + (end.getNano() == 0 ? 0 : 1)};
    }

    Map<String, Object> query(Instant from, Instant to, String method, String route, int seconds, PageRequest page) {
        long[] bounds = window(from, to, clock);
        if (!Set.of(1, 10, 60, 300).contains(seconds)) throw BusinessException.validation("不支持的时间桶");
        List<Route> keys = samples.keySet().stream()
                .filter(k -> method == null || method.equals(k.method))
                .filter(k -> route == null || route.equals(k.route)).toList();
        if (keys.isEmpty()) throw BusinessException.validation("接口未注册");
        long first = Math.floorDiv(bounds[0], seconds);
        long last = Math.floorDiv(bounds[1] - 1, seconds);
        long total = (last - first + 1) * keys.size();
        List<Bucket> items = new ArrayList<>();
        // 只聚合当前页，避免按秒查询全天时构造数百万个空桶。
        for (long i = page.offset(); i < total && items.size() < page.size(); i++) {
            Route key = keys.get((int) (i % keys.size()));
            long start = (last - i / keys.size()) * seconds;
            Counts sum = Counts.ZERO;
            long peak = 0;
            for (Counts c : range(key, Math.max(bounds[0], start), Math.min(bounds[1], start + seconds)).values()) {
                sum = sum.plus(c);
                peak = Math.max(peak, c.total);
            }
            items.add(new Bucket(key.method, key.route, Instant.ofEpochSecond(start), seconds,
                    sum.total, sum.client, sum.server, (double) sum.total / seconds, peak));
        }
        return page.result(items, total);
    }
}

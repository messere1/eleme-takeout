package cn.edu.tju.takeout.monitor;

import cn.edu.tju.takeout.auth.*;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import jakarta.annotation.PreDestroy;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

@Component
@ConditionalOnProperty(name = "monitor.http.enabled", matchIfMissing = true)
class MonitorHttpServer {
    private final ApiMetrics metrics;
    private final JwtService jwt;
    private final AccountStatusService accounts;
    private final Clock clock;
    private final int port;
    private HttpServer server;
    private ExecutorService executor;
    private WalletMonitor wallets;

    @org.springframework.beans.factory.annotation.Autowired
    void configureWalletMonitor(WalletMonitor wallets) { this.wallets=wallets; }

    MonitorHttpServer(ApiMetrics metrics, JwtService jwt, AccountStatusService accounts, Clock clock,
                      @Value("${monitor.http.port:8888}") int port) {
        this.metrics = metrics;
        this.jwt = jwt;
        this.accounts = accounts;
        this.clock = clock;
        this.port = port;
    }

    @EventListener(ApplicationReadyEvent.class)
    void start() {
        try {
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 16);
            executor = Executors.newFixedThreadPool(4);
            server.setExecutor(executor);
            server.createContext("/apistat", this::handle);
            server.start();
        } catch (IOException ex) {
            org.slf4j.LoggerFactory.getLogger(getClass()).error("监控端口 {} 启动失败，业务接口仍可用", port, ex);
        }
    }

    int port() {
        return server == null ? -1 : server.getAddress().getPort();
    }

    @PreDestroy
    void stop() {
        if (server != null) server.stop(0);
        if (executor != null) executor.shutdownNow();
    }

    private void handle(HttpExchange exchange) throws IOException {
        try (exchange) {
            if (!"/apistat".equals(exchange.getRequestURI().getPath())) {
                respond(exchange, 404, "地址不存在");
                return;
            }
            if (!"GET".equals(exchange.getRequestMethod())) {
                exchange.getResponseHeaders().set("Allow", "GET");
                respond(exchange, 405, "仅支持 GET");
                return;
            }
            String header = exchange.getRequestHeaders().getFirst("Authorization");
            if (header == null) {
                respond(exchange, 200, "仅管理员可查看数据，请携带 Authorization Bearer 令牌访问。");
                return;
            }
            String content;
            try {
                if (!header.startsWith("Bearer ")) throw new IllegalArgumentException();
                JwtClaims claims = jwt.parse(header.substring(7));
                if (!"ADMIN".equals(claims.role())) {
                    respond(exchange, 403, "需要管理员权限");
                    return;
                }
                if (!accounts.isUsable(Long.valueOf(claims.subject()), claims.role())) {
                    throw new IllegalArgumentException();
                }
                content = table(clock.instant().getEpochSecond());
            } catch (IllegalArgumentException ex) {
                respond(exchange, 401, "请重新登录");
                return;
            } catch (RuntimeException ex) {
                respond(exchange, 503, "监控服务暂不可用");
                return;
            }
            respond(exchange, 200, content);
        }
    }

    private String table(long end) {
        StringBuilder html = new StringBuilder("<p>最近 60 个完整秒内有请求的接口</p><table border=1>"
                + "<tr><th>接口</th><th>TPS 趋势</th><th>峰值</th><th>请求</th><th>4xx</th><th>5xx</th></tr>");
        for (ApiMetrics.Route key : metrics.routes()) {
            var series = metrics.range(key, end - 60, end);
            if (series.isEmpty()) continue;
            ApiMetrics.Counts[] snapshot = new ApiMetrics.Counts[60];
            long peak = 1;
            boolean hasData = false;
            for (int i = 0; i < 60; i++) {
                ApiMetrics.Counts count = series.getOrDefault(end - 60 + i, ApiMetrics.Counts.ZERO);
                snapshot[i] = count;
                if (count.total() > 0) hasData = true;
                if (count.total() > peak) peak = count.total();
            }
            if (!hasData) continue;
            ApiMetrics.Counts sum = ApiMetrics.Counts.ZERO;
            html.append("<tr><td>").append(HtmlUtils.htmlEscape(key.method() + " " + key.route()))
                    .append("</td><td><svg width='240' height='44'><polyline fill='none' stroke='teal' points='");
            for (int i = 0; i < 60; i++) {
                var count = snapshot[i];
                sum = sum.plus(count);
                html.append(i * 4).append(',').append(42 - 40 * count.total() / peak).append(' ');
            }
            html.append("'/></svg></td><td>").append(peak).append("</td><td>").append(sum.total())
                    .append("</td><td>").append(sum.client()).append("</td><td>").append(sum.server()).append("</td></tr>");
        }
        html.append("</table>");
        if (wallets!=null) {
            var report=wallets.report(new cn.edu.tju.takeout.common.PageRequest(1,20));
            html.append("<h2>钱包告警（").append(report.get("total")).append("）</h2>");
            for (Object item:(java.util.List<?>)report.get("items")) {
                WalletMonitor.Alert alert=(WalletMonitor.Alert)item;
                html.append("<p>").append(HtmlUtils.htmlEscape(alert.role())).append(" #").append(alert.ownerId());
                if (alert.deadline()!=null)
                    html.append(alert.suspended()?" 已暂停新单":" 欠款超限").append("，本金 ").append(alert.principal())
                        .append("，限额 ").append(alert.debtLimit()).append("，补足期限 ").append(alert.deadline());
                if (alert.issues()!=null) html.append(" ").append(HtmlUtils.htmlEscape(alert.issues()));
                html.append("</p>");
            }
        }
        return html.toString();
    }

    private void respond(HttpExchange exchange, int status, String content) throws IOException {
        byte[] body = ("<!doctype html><meta charset=utf-8><title>API TPS</title><h1>API TPS</h1>" + content)
                .getBytes(StandardCharsets.UTF_8);
        var headers = exchange.getResponseHeaders();
        headers.set("Content-Type", "text/html; charset=UTF-8");
        headers.set("Cache-Control", "no-store");
        headers.set("Content-Security-Policy", "default-src 'none'; frame-ancestors 'none'");
        exchange.sendResponseHeaders(status, body.length);
        exchange.getResponseBody().write(body);
    }
}

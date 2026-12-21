package cn.edu.tju.takeout.monitor;

import cn.edu.tju.takeout.auth.UserPrincipal;
import cn.edu.tju.takeout.common.*;
import com.fasterxml.jackson.core.JsonProcessingException;
import jakarta.validation.Valid;
import java.time.Instant;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v2/admin")
public class MonitorController {
    private final ApiMetrics metrics;
    private final AlertService alerts;

    private final WalletMonitor walletMonitor;

    @GetMapping("/wallet-alerts")
    ApiResponse<?> walletAlerts(@RequestParam(defaultValue="1") int page,@RequestParam(defaultValue="20") int size) {
        return ApiResponse.success(walletMonitor.report(new PageRequest(page,size)));
    }

    public MonitorController(ApiMetrics metrics, AlertService alerts, WalletMonitor walletMonitor) {
        this.walletMonitor = walletMonitor;
        this.metrics = metrics;
        this.alerts = alerts;
    }

    @GetMapping("/api-alert-options")
    ApiResponse<?> options() {
        return ApiResponse.success(alerts.options());
    }

    @GetMapping("/api-metrics/live")
    ApiResponse<?> live() {
        return ApiResponse.success(metrics.live());
    }

    @GetMapping("/api-metrics")
    ApiResponse<?> metrics(@RequestParam(required = false) Instant from, @RequestParam(required = false) Instant to,
            @RequestParam(required = false) String method, @RequestParam(required = false) String route,
            @RequestParam(defaultValue = "60") int bucketSeconds,
            @RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.success(metrics.query(from, to, method, route, bucketSeconds, new PageRequest(page, size)));
    }

    @GetMapping("/api-alert-rules")
    ApiResponse<?> rules(@RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.success(alerts.rules(new PageRequest(page, size)));
    }

    @PostMapping("/api-alert-rules")
    @ResponseStatus(HttpStatus.CREATED)
    ApiResponse<?> create(@AuthenticationPrincipal UserPrincipal admin,
            @RequestHeader(value = "Idempotency-Key", required = false) String key,
            @Valid @RequestBody AlertService.Input input) throws JsonProcessingException {
        return ApiResponse.success(alerts.create(admin.userId(), key, input));
    }

    @PatchMapping("/api-alert-rules/{id}")
    ApiResponse<?> update(@AuthenticationPrincipal UserPrincipal admin,
            @PathVariable String id, @Valid @RequestBody AlertService.Input input) {
        return ApiResponse.success(alerts.update(admin.userId(), id, input));
    }

    @GetMapping("/api-alert-events")
    ApiResponse<?> events(@RequestParam(required = false) String ruleId,
            @RequestParam(required = false) Instant from, @RequestParam(required = false) Instant to,
            @RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.success(alerts.events(ruleId, from, to, new PageRequest(page, size)));
    }

    @ExceptionHandler(DataAccessException.class)
    @ResponseStatus(HttpStatus.SERVICE_UNAVAILABLE)
    ApiResponse<?> unavailable() {
        return ApiResponse.failure("SERVICE_UNAVAILABLE", "监控存储暂不可用", null);
    }
}

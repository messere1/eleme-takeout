package cn.edu.tju.takeout.monitor;

import cn.edu.tju.takeout.admin.RuleAudit;

import cn.edu.tju.takeout.common.BusinessException;
import cn.edu.tju.takeout.common.PageRequest;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.constraints.*;
import java.sql.*;
import java.time.*;
import java.util.*;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class AlertService {
    public record Input(@NotBlank String method, @NotBlank String route, @NotBlank String metric,
                 @Positive int threshold, @Min(1) @Max(86400) int cooldownSeconds,
                 @NotEmpty List<@NotBlank String> channels, @NotNull Boolean enabled, Long expectedVersion) {}
    public record Rule(String ruleId, long version, String method, String route, String metric, int threshold,
                int cooldownSeconds, List<String> channels, boolean enabled) {}
    public record Delivery(String channel, String status, int attempts, Instant lastAttemptAt) {}
    public record Event(String eventId, String ruleId, String method, String route, String metric,
                        long observedValue, int threshold, Instant triggeredAt, List<Delivery> deliveries) {}

    private final JdbcTemplate db;
    private final ObjectMapper json;
    private final ApiMetrics samples;
    private final Clock clock;
    private final RuleAudit audit;
    private final TransactionTemplate tx;
    private final Map<String, AlertMetric> metrics;
    private final Map<String, AlertChannel> channels;

    public AlertService(JdbcTemplate db, ObjectMapper json, ApiMetrics samples, Clock clock, RuleAudit audit,
                        TransactionTemplate tx, Map<String, AlertMetric> metrics, Map<String, AlertChannel> channels) {
        this.db = db;
        this.audit = audit;
        this.json = json;
        this.samples = samples;
        this.clock = clock;
        this.tx = tx;
        this.metrics = metrics;
        this.channels = channels;
    }

    Map<String, Object> options() {
        return Map.of("routes", samples.routes(), "channels", channels.keySet().stream().sorted().toList(),
                "metrics", metrics.keySet().stream().sorted().toList());
    }

    private Rule rule(ResultSet rs, int index) throws SQLException {
        return new Rule(rs.getString("id"), rs.getLong("version"), rs.getString("method"),
                rs.getString("route"), rs.getString("metric"), rs.getInt("threshold"),
                rs.getInt("cooldown"), List.of(rs.getString("channels").split(",")), rs.getBoolean("enabled"));
    }

    Map<String, Object> rules(PageRequest page) {
        long count = Objects.requireNonNull(db.queryForObject("select count(*) from api_alert_rule", Long.class));
        return page.result(db.query("select * from api_alert_rule order by id limit ? offset ?",
                this::rule, page.size(), page.offset()), count);
    }

    private String activeKey(Input in) {
        if (!samples.registered(in.method, in.route) || !metrics.containsKey(in.metric)
                || !channels.keySet().containsAll(in.channels)
                || new HashSet<>(in.channels).size() != in.channels.size()) {
            throw BusinessException.validation("路由、指标或通知通道无效，当前仅支持已配置通道");
        }
        return in.enabled ? in.method + " " + in.route + " " + in.metric : null;
    }

    @Transactional
    public Rule create(long admin, String key, Input in) throws JsonProcessingException {
        if (key == null || !key.matches("[!-~]{1,128}") || in.expectedVersion != null) {
            throw BusinessException.validation("请检查 Idempotency-Key 和创建参数");
        }
        String payload = json.writeValueAsString(in);
        var saved = db.queryForList("select payload,result_json from api_alert_creation where admin_id=? and request_key=?",
                admin, key);
        if (!saved.isEmpty()) {
            if (!payload.equals(saved.get(0).get("payload"))) {
                throw new BusinessException(HttpStatus.CONFLICT, "IDEMPOTENCY_CONFLICT", "幂等键已用于其他请求");
            }
            return json.readValue((String) saved.get(0).get("result_json"), Rule.class);
        }
        String active = activeKey(in);
        Rule result = new Rule(UUID.randomUUID().toString(), 1, in.method, in.route, in.metric,
                in.threshold, in.cooldownSeconds, in.channels, in.enabled);
        try {
            db.update("insert into api_alert_creation(admin_id,request_key,payload,result_json) values(?,?,?,?)",
                    admin, key, payload, json.writeValueAsString(result));
        } catch (DuplicateKeyException ex) {
            throw new BusinessException(HttpStatus.CONFLICT, "REQUEST_IN_PROGRESS", "请使用原键重试");
        }
        try {
            db.update("""
                    insert into api_alert_rule(id,version,method,route,metric,threshold,cooldown,channels,
                    enabled,active_key,effective_sec) values(?,1,?,?,?,?,?,?,?,?,?)
                    """, result.ruleId, in.method, in.route, in.metric, in.threshold, in.cooldownSeconds,
                    String.join(",", in.channels), in.enabled, active, clock.instant().getEpochSecond());
        } catch (DuplicateKeyException ex) {
            throw BusinessException.conflict("已存在启用的同类规则");
        }
        audit.record(admin, RuleAudit.Type.API_ALERT, result.ruleId, null, result);
        return result;
    }

    @Transactional
    public Rule update(long admin, String id, Input in) {
        if (in.expectedVersion == null || in.expectedVersion < 1) throw BusinessException.validation("版本无效");
        String active = activeKey(in);
        Rule before = db.query("select * from api_alert_rule where id=? for update", this::rule, id)
                .stream().findFirst().orElseThrow(() -> BusinessException.notFound("告警规则不存在"));
        try {
            int changed = db.update("""
                    update api_alert_rule set version=version+1,method=?,route=?,metric=?,threshold=?,cooldown=?,
                    channels=?,enabled=?,active_key=?,effective_sec=?,
                    last_sec=case when method=? and route=? and metric=? then last_sec end
                    where id=? and version=?
                    """, in.method, in.route, in.metric, in.threshold, in.cooldownSeconds,
                    String.join(",", in.channels), in.enabled, active, clock.instant().getEpochSecond(),
                    in.method, in.route, in.metric, id, in.expectedVersion);
            if (changed == 0) {
                throw new BusinessException(HttpStatus.CONFLICT, "VERSION_CONFLICT", "请刷新规则版本");
            }
        } catch (DuplicateKeyException ex) {
            throw BusinessException.conflict("已存在启用的同类规则");
        }
        Rule after = db.queryForObject("select * from api_alert_rule where id=?", this::rule, id);
        audit.record(admin, RuleAudit.Type.API_ALERT, id, before, after);
        return after;
    }

    private Event event(ResultSet rs, int index) throws SQLException {
        return new Event(rs.getString("id"), rs.getString("rule_id"), rs.getString("method"),
                rs.getString("route"), rs.getString("metric"), rs.getLong("observed"),
                rs.getInt("threshold"), Instant.ofEpochSecond(rs.getLong("triggered_sec")), new ArrayList<>());
    }

    Map<String, Object> events(String id, Instant from, Instant to, PageRequest page) {
        if (id != null && id.isBlank()) throw BusinessException.validation("规则编号不能为空");
        long[] bounds = ApiMetrics.window(from, to, clock);
        // 事件时间戳为整秒，不应包含早于 from 的触发记录。
        if (from != null && from.getNano() != 0) bounds[0]++;
        String where = " from api_alert_event where triggered_sec>=? and triggered_sec<?";
        List<Object> args = new ArrayList<>(List.of(bounds[0], bounds[1]));
        if (id != null) {
            where += " and rule_id=?";
            args.add(id);
        }
        long count = Objects.requireNonNull(db.queryForObject("select count(*)" + where, Long.class, args.toArray()));
        args.add(page.size());
        args.add(page.offset());
        List<Event> events = db.query("select *" + where + " order by triggered_sec desc,id desc limit ? offset ?",
                this::event, args.toArray());
        if (!events.isEmpty()) {
            Map<String, Event> byId = new HashMap<>();
            events.forEach(event -> byId.put(event.eventId, event));
            String placeholders = String.join(",", Collections.nCopies(events.size(), "?"));
            db.query("select * from api_alert_delivery where event_id in (" + placeholders + ") order by channel",
                    rs -> {
                        byId.get(rs.getString("event_id")).deliveries.add(new Delivery(
                                rs.getString("channel"), rs.getString("status"), rs.getInt("attempts"),
                                rs.getObject("attempted_sec") == null ? null : Instant.ofEpochSecond(rs.getLong("attempted_sec"))));
                    }, byId.keySet().toArray());
        }
        return page.result(events, count);
    }

    void evaluate(long start, long end) {
        for (Rule rule : db.query("select * from api_alert_rule where enabled=true", this::rule)) {
            AlertMetric metric = metrics.get(rule.metric);
            if (metric == null) continue;
            samples.range(new ApiMetrics.Route(rule.method, rule.route), start, end).forEach((second, counts) -> {
                long value = metric.value(counts.total(), counts.client(), counts.server());
                if (value > rule.threshold) tx.executeWithoutResult(status -> trigger(rule, second, value));
            });
        }
    }

    private void trigger(Rule rule, long second, long value) {
        int changed = db.update("""
                update api_alert_rule set last_sec=? where id=? and enabled=true and version=? and effective_sec<=?
                and (last_sec is null or last_sec<=?)
                """, second, rule.ruleId, rule.version, second, second - rule.cooldownSeconds);
        if (changed == 0) return;
        String id = UUID.randomUUID().toString();
        db.update("""
                insert into api_alert_event(id,rule_id,method,route,metric,observed,threshold,triggered_sec)
                values(?,?,?,?,?,?,?,?)
                """, id, rule.ruleId, rule.method, rule.route, rule.metric, value, rule.threshold, second);
        for (String channel : rule.channels) {
            db.update("insert into api_alert_delivery(event_id,channel,status,attempts) values(?,?,'PENDING',0)", id, channel);
        }
    }

    void deliver(long now) {
        db.query("""
                select e.*,d.channel from api_alert_event e join api_alert_delivery d on e.id=d.event_id
                where d.status in ('PENDING','FAILED') and d.attempts<3
                and (d.attempted_sec is null or d.attempted_sec<=?) order by e.triggered_sec limit 100
                """, (rs, i) -> Map.entry(event(rs, i), rs.getString("channel")), now - 10).forEach(item -> {
            int claimed = db.update("""
                    update api_alert_delivery set status='SENDING',attempts=attempts+1,attempted_sec=?
                    where event_id=? and channel=? and status in ('PENDING','FAILED') and attempts<3
                    and (attempted_sec is null or attempted_sec<=?)
                    """, now, item.getKey().eventId, item.getValue(), now - 10);
            if (claimed == 0) return;
            String status = "SENT";
            try {
                AlertChannel target = channels.get(item.getValue());
                if (target == null) throw new IllegalStateException("未知告警通道: " + item.getValue());
                target.send(item.getKey());
            } catch (Exception ex) {
                status = "FAILED";
                LoggerFactory.getLogger(AlertService.class).warn("告警投递失败 {} {}", item.getKey().eventId, item.getValue());
            }
            db.update("""
                    update api_alert_delivery set status=?
                    where event_id=? and channel=? and status='SENDING'
                    """, status, item.getKey().eventId, item.getValue());
        });
    }
}

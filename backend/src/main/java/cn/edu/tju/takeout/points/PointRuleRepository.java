package cn.edu.tju.takeout.points;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
class PointRuleRepository {
    private final JdbcTemplate db;

    PointRuleRepository(JdbcTemplate db) {
        this.db = db;
    }

    private PointRule read(ResultSet r, int index) throws SQLException {
        return new PointRule(r.getLong("rule_id"), r.getInt("version"),
                PointRule.Kind.valueOf(r.getString("kind")), PointRule.Channel.valueOf(r.getString("channel")),
                r.getBoolean("enabled"), r.getTimestamp("effective_from").toInstant(),
                r.getTimestamp("effective_to").toInstant(), r.getInt("priority"),
                new PointRule.Config(r.getObject("fixed_points", Integer.class), r.getInt("points_per_yuan"),
                        r.getObject("valid_days", Integer.class), r.getObject("max_discount_bps", Integer.class)));
    }

    Optional<PointRule> active(PointRule.Channel channel, Instant at) {
        Timestamp time = Timestamp.from(at);
        return db.query("""
                SELECT * FROM point_rules r WHERE channel=? AND enabled AND effective_from<=? AND effective_to>?
                AND recorded_at<=? AND NOT EXISTS (SELECT 1 FROM point_rules n WHERE n.rule_id=r.rule_id
                    AND n.version>r.version AND n.recorded_at<=?)
                ORDER BY priority DESC,recorded_at DESC,version DESC,rule_id DESC LIMIT 1
                """, this::read, channel.name(), time, time, time, time).stream().findFirst();
    }

    List<PointRule> history(PointRule.Kind kind, PointRule.Channel channel) {
        return db.query("SELECT * FROM point_rules WHERE kind=COALESCE(?,kind) AND channel=COALESCE(?,channel)"
                + " ORDER BY rule_id DESC,version DESC", this::read,
                kind == null ? null : kind.name(), channel == null ? null : channel.name());
    }

    Optional<PointRule> latest(long id) {
        db.queryForList("SELECT rule_id FROM point_rules WHERE rule_id=? AND version=1 FOR UPDATE", id);
        return db.query("SELECT * FROM point_rules WHERE rule_id=? ORDER BY version DESC LIMIT 1",
                this::read, id).stream().findFirst();
    }

    Optional<PointRule> replay(long actor, String key) {
        db.queryForList("SELECT id FROM administrators WHERE id=? FOR UPDATE", actor);
        return db.query("SELECT * FROM point_rules WHERE creator=? AND request_key=?", this::read, actor, key)
                .stream().findFirst();
    }

    long nextId() {
        Long id = db.queryForObject("SELECT nextval('point_ids')", Long.class);
        if (id == null) throw new IllegalStateException("积分序列 point_ids 未返回编号");
        return id;
    }

    void insert(PointRule rule, Instant now, Long actor, String key) {
        var c = rule.config();
        db.update("""
                INSERT INTO point_rules(rule_id,version,kind,channel,enabled,priority,effective_from,effective_to,
                    recorded_at,fixed_points,points_per_yuan,valid_days,max_discount_bps,creator,request_key)
                VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                """, rule.ruleId(), rule.version(), rule.kind().name(), rule.channel().name(), rule.enabled(),
                rule.priority(), Timestamp.from(rule.effectiveFrom()), Timestamp.from(rule.effectiveTo()),
                Timestamp.from(now), c.fixedPoints(), c.pointsPerYuan(), c.validDays(), c.maxDiscountBps(), actor, key);
    }
}

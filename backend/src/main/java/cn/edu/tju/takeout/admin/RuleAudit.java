package cn.edu.tju.takeout.admin;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
public class RuleAudit {
    public enum Type { POINT, API_ALERT }

    private final JdbcTemplate db;
    private final ObjectMapper json;

    public RuleAudit(JdbcTemplate db, ObjectMapper json) {
        this.db = db;
        this.json = json;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public <T> void record(long actor, Type type, String id, T before, T after) {
        try {
            db.update("""
                    INSERT INTO admin_rule_audit(admin_id, action, rule_type, rule_id, before_json, after_json)
                    VALUES (?, ?, ?, ?, ?, ?)
                    """, actor, before == null ? "CREATE" : "UPDATE", type.name(), id,
                    before == null ? null : json.writeValueAsString(before), json.writeValueAsString(after));
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("无法保存规则审计快照", ex);
        }
    }
}

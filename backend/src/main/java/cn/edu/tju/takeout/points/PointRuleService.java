package cn.edu.tju.takeout.points;

import cn.edu.tju.takeout.admin.RuleAudit;

import cn.edu.tju.takeout.common.BusinessException;
import cn.edu.tju.takeout.common.PageRequest;
import java.time.Clock;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class PointRuleService {
    private final PointRuleRepository rules;
    private final Clock clock;
    private final RuleAudit audit;

    PointRuleService(PointRuleRepository rules, Clock clock, RuleAudit audit) {
        this.audit = audit;
        this.rules = rules;
        this.clock = clock;
    }

    Map<String,Object> list(PointRule.Kind kind, PointRule.Channel channel, PageRequest page) {
        if (kind != null && channel != null && (kind == PointRule.Kind.REDEEM) != (channel == PointRule.Channel.ORDER_CHECKOUT)) {
            throw BusinessException.validation("渠道与规则类型不匹配");
        }
        var all = rules.history(kind, channel);
        return page.result(all.stream().skip(page.offset()).limit(page.size()).toList(), all.size());
    }

    @Transactional
    public PointRule create(long actor, String key, PointRule.Request request) {
        if (key == null || !key.matches("[!-~]{1,128}")) {
            throw BusinessException.validation("请提供有效的 Idempotency-Key");
        }
        var prior = rules.replay(actor, key);
        if (prior.isPresent()) {
            if (!prior.get().equals(request.create(prior.get().ruleId()))) {
                throw new BusinessException(HttpStatus.CONFLICT, "IDEMPOTENCY_CONFLICT", "同一请求标识对应不同参数");
            }
            return prior.get();
        }
        var rule = request.create(rules.nextId());
        rules.insert(rule, clock.instant(), actor, key);
        audit.record(actor, RuleAudit.Type.POINT, Long.toString(rule.ruleId()), null, rule);
        return rule;
    }

    @Transactional
    public PointRule toggle(long actor, long id, PointRule.Toggle change) {
        if (change.enabled() == null || change.expectedVersion() == null || change.expectedVersion() < 1) {
            throw BusinessException.validation("请提供开关状态和有效版本");
        }
        var old = rules.latest(id).orElseThrow(() -> BusinessException.notFound("积分规则不存在"));
        if (old.version() != change.expectedVersion()) {
            throw new BusinessException(HttpStatus.CONFLICT, "VERSION_CONFLICT", "规则版本已变更");
        }
        var rule = new PointRule(id, old.version()+1, old.kind(), old.channel(), change.enabled(),
                old.effectiveFrom(), old.effectiveTo(), old.priority(), old.config());
        rules.insert(rule, clock.instant(), null, null);
        audit.record(actor, RuleAudit.Type.POINT, Long.toString(id), old, rule);
        return rule;
    }
}

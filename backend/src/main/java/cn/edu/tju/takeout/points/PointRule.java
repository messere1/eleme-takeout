package cn.edu.tju.takeout.points;

import static cn.edu.tju.takeout.common.BusinessException.validation;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

public record PointRule(long ruleId, int version, Kind kind, Channel channel, boolean enabled,
                        Instant effectiveFrom, Instant effectiveTo, int priority, Config config) {
    public record Toggle(Boolean enabled, Integer expectedVersion) {}

    public enum Kind { EARN, REDEEM }
    public enum Channel { ORDER_COMPLETED, REVIEW_PUBLISHED, CAMPAIGN_COMPLETED, ORDER_CHECKOUT }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Config(Integer fixedPoints, Integer pointsPerYuan, Integer validDays, Integer maxDiscountBps) {}

    public record Request(Kind kind, Channel channel, Boolean enabled, Instant effectiveFrom,
                          Instant effectiveTo, Integer priority, Config config) {
        PointRule create(long id) {
            if (kind == null || channel == null || enabled == null || priority == null || priority < 0
                    || effectiveFrom == null || effectiveTo == null
                    || config == null || config.pointsPerYuan == null || config.pointsPerYuan < 0
                    || (kind == Kind.REDEEM) != (channel == Channel.ORDER_CHECKOUT)) {
                throw validation("积分规则或生效区间无效");
            }
            Instant from = effectiveFrom.truncatedTo(ChronoUnit.MICROS);
            Instant to = effectiveTo.truncatedTo(ChronoUnit.MICROS);
            if (!from.isBefore(to)) {
                throw validation("积分规则或生效区间无效");
            }
            if (kind == Kind.EARN) {
                if (config.fixedPoints == null || config.fixedPoints < 0 || config.validDays == null
                        || config.validDays < 1 || config.validDays > 3650 || config.maxDiscountBps != null
                        || (config.fixedPoints == 0 && (config.pointsPerYuan == 0 || channel != Channel.ORDER_COMPLETED))) {
                    throw validation("积分奖励配置无效");
                }
            } else if (config.pointsPerYuan == 0 || config.maxDiscountBps == null
                    || config.maxDiscountBps < 1 || config.maxDiscountBps > 9999
                    || config.fixedPoints != null || config.validDays != null) {
                throw validation("抵扣规则无效");
            }
            return new PointRule(id, 1, kind, channel, enabled, from, to, priority, config);
        }
    }

    long reward(BigDecimal paid) {
        if (channel != Channel.ORDER_COMPLETED) return config.fixedPoints;
        try {
            return paid.multiply(BigDecimal.valueOf(config.pointsPerYuan))
                    .setScale(0, RoundingMode.DOWN).add(BigDecimal.valueOf(config.fixedPoints)).longValueExact();
        } catch (ArithmeticException ex) {
            throw validation("积分奖励计算超出范围");
        }
    }

    BigDecimal discount(BigDecimal amount, long points) {
        BigDecimal value = BigDecimal.valueOf(points).divide(BigDecimal.valueOf(config.pointsPerYuan), 2, RoundingMode.DOWN);
        BigDecimal limit = amount.multiply(BigDecimal.valueOf(config.maxDiscountBps, 4));
        if (value.signum() <= 0 || value.compareTo(limit) > 0
                || amount.subtract(value).compareTo(new BigDecimal("0.01")) < 0) {
            throw validation("积分抵扣金额为零或超出限制");
        }
        if (BigDecimal.valueOf(points).compareTo(value.multiply(BigDecimal.valueOf(config.pointsPerYuan))) != 0) {
            throw validation("积分抵扣数量须为有效抵扣单位的整数倍");
        }
        return value;
    }
}

package cn.edu.tju.takeout.points;

import cn.edu.tju.takeout.common.BusinessException;
import java.math.BigDecimal;
import java.math.RoundingMode;

final class PointAmounts {
    private PointAmounts() {}

    static BigDecimal money(BigDecimal value) {
        if (value == null || value.signum() <= 0 || value.stripTrailingZeros().scale() > 2
                || value.precision() - value.scale() > 16) {
            throw BusinessException.validation("金额必须精确到分且为正数");
        }
        return value.setScale(2, RoundingMode.UNNECESSARY);
    }

    static BigDecimal share(BigDecimal total, long part, long count) {
        return total.multiply(BigDecimal.valueOf(part)).divide(BigDecimal.valueOf(count), 2, RoundingMode.DOWN);
    }

    static long proportion(long points, BigDecimal amount, BigDecimal paid) {
        return amount.multiply(BigDecimal.valueOf(points)).divide(paid, 0, RoundingMode.DOWN).longValueExact();
    }
}

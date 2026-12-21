package cn.edu.tju.takeout.wallet;

import cn.edu.tju.takeout.common.BusinessException;
import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.*;
import java.util.*;
import org.springframework.http.HttpStatus;

final class WalletData {
    private WalletData() {}

    static String id() { return UUID.randomUUID().toString(); }
    static BigDecimal yuan(long cents) { return BigDecimal.valueOf(cents, 2); }
    static String money(long cents) { return yuan(cents).toPlainString(); }
    static long cents(BigDecimal amount) { return amount.movePointRight(2).longValueExact(); }
    static long rate(long amount, long bps) { return ratio(amount, bps, 10000); }
    static long ratio(long amount, long part, long total) {
        return BigDecimal.valueOf(amount).multiply(BigDecimal.valueOf(part))
                .divide(BigDecimal.valueOf(total), 0, RoundingMode.HALF_UP).longValueExact();
    }

    static long amount(JsonNode body) { return amount(body, "amount", false); }
    static long amount(JsonNode body, String field, boolean allowZero) {
        String value = text(body, field, 11);
        if (!value.matches("(0|[1-9][0-9]{0,7})([.][0-9]{1,2})?")) throw invalid(field);
        long result = cents(new BigDecimal(value));
        if (!allowZero && result == 0) throw invalid(field);
        return result;
    }

    static String text(JsonNode body, String field, int length) {
        JsonNode node = body.path(field);
        if (!node.isTextual() || node.asText().isBlank() || node.asText().length() > length) throw invalid(field);
        return node.asText();
    }

    static long integer(JsonNode body, String field, long min, long max) {
        JsonNode node = body.path(field);
        if (!node.isIntegralNumber() || !node.canConvertToLong() || node.longValue() < min || node.longValue() > max)
            throw invalid(field);
        return node.longValue();
    }

    static long number(Map<String,Object> row, String field) { return ((Number) row.get(field)).longValue(); }
    static java.sql.Timestamp timestamp(Instant time) { return time == null ? null : java.sql.Timestamp.from(time); }
    static Instant instant(Map<String,Object> row, String field) {
        Object value = row.get(field);
        if (value == null) return null;
        if (value instanceof java.util.Date date) return date.toInstant();
        return ((OffsetDateTime) value).toInstant();
    }

    static Map<String,Object> fields(Object... pairs) {
        Map<String,Object> map = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) map.put((String) pairs[i], pairs[i+1]);
        return map;
    }

    static BusinessException invalid(String field) { return BusinessException.validation(field + " 参数不合法"); }
    static BusinessException conflict(String code, String message) {
        return new BusinessException(HttpStatus.CONFLICT, code, message);
    }
    static BusinessException insufficient() { return conflict("INSUFFICIENT_FUNDS", "可用资金不足"); }
    static BusinessException unavailable() {
        return new BusinessException(HttpStatus.SERVICE_UNAVAILABLE,"SERVICE_UNAVAILABLE","模拟通道或规则暂不可用");
    }
}

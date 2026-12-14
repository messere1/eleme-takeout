package cn.edu.tju.takeout.common;

import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.HttpStatus;

/** 页码从 1 开始。Mapper 使用 int 偏移量，必须在转换前检查上限。 */
public record PageRequest(int page, int size) {
    private static final int MAX_SIZE = 100;

    public PageRequest {
        if (page < 1 || size < 1 || size > MAX_SIZE || (page - 1L) * size > Integer.MAX_VALUE) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "分页参数不合法");
        }
    }

    public int offset() {
        return (page - 1) * size;
    }

    public int totalPages(long total) {
        return total == 0 ? 0 : (int) (1 + (total - 1) / size);
    }

    public Map<String, Object> result(Object items, long total) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("items", items);
        result.put("page", page);
        result.put("size", size);
        result.put("total", total);
        result.put("totalPages", totalPages(total));
        return result;
    }
}

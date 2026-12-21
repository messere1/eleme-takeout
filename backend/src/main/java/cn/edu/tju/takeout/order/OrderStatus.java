package cn.edu.tju.takeout.order;

import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

/** 与数据库和接口中的状态编码一致。条件更新仍由 Mapper 原子执行。 */
public enum OrderStatus {
    CREATED, ACCEPTED, DELIVERING, DELIVERED, COMPLETED, CANCELLED;

    public static final Set<String> CODES = Arrays.stream(values())
            .map(Enum::name).collect(Collectors.toUnmodifiableSet());
}

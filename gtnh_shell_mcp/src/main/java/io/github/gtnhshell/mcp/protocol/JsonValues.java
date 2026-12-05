package io.github.gtnhshell.mcp.protocol;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 只拷贝 JSON 值，绝不让游戏对象漏进反射序列化。
 */
final class JsonValues {

    /** 最大嵌套深度。 */
    private static final int MAX_DEPTH = 32;

    /** 最大节点数。 */
    private static final int MAX_VALUES = 100000;

    /** 工具类不实例化。 */
    private JsonValues() {}

    /**
     * 深拷贝一张表。
     *
     * @param source 源表。
     * @return 副本。
     */
    @SuppressWarnings("unchecked")
    static Map<String, Object> copyMap(Map<String, Object> source) {
        return (Map<String, Object>) copy(source, 0, new int[] { MAX_VALUES });
    }

    /**
     * 深拷贝一个值。
     *
     * @param value     源值。
     * @param depth     当前深度。
     * @param remaining 剩余节点预算。
     * @return 副本。
     */
    private static Object copy(Object value, int depth, int[] remaining) {
        if (depth > MAX_DEPTH || --remaining[0] < 0) {
            throw new IllegalArgumentException("JSON value exceeds complexity limit");
        }
        if (value == null || value instanceof String
            || value instanceof Boolean
            || value instanceof Byte
            || value instanceof Short
            || value instanceof Integer
            || value instanceof Long
            || value instanceof BigInteger
            || value instanceof BigDecimal) {
            return value;
        }
        if (value instanceof Double || value instanceof Float) {
            if (!Double.isFinite(((Number) value).doubleValue())) {
                throw new IllegalArgumentException("JSON numbers must be finite");
            }
            return value;
        }
        if (value instanceof Map<?, ?>) {
            Map<String, Object> result = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : ((Map<?, ?>) value).entrySet()) {
                if (!(entry.getKey() instanceof String)) {
                    throw new IllegalArgumentException("JSON object keys must be strings");
                }
                result.put((String) entry.getKey(), copy(entry.getValue(), depth + 1, remaining));
            }
            return Collections.unmodifiableMap(result);
        }
        if (value instanceof List<?>) {
            List<Object> result = new ArrayList<>();
            for (Object item : (List<?>) value) {
                result.add(copy(item, depth + 1, remaining));
            }
            return Collections.unmodifiableList(result);
        }
        throw new IllegalArgumentException("Only detached JSON values are allowed");
    }
}

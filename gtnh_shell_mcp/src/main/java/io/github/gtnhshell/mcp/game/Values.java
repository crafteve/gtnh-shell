package io.github.gtnhshell.mcp.game;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 拼 JSON 表的小工具。
 */
public final class Values {

    /** 工具类不实例化。 */
    private Values() {}

    /**
     * 按键值对拼表。
     *
     * @param values 键、值交替。
     * @return 拼好的表。
     */
    public static Map<String, Object> map(Object... values) {
        Map<String, Object> result = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            result.put((String) values[i], values[i + 1]);
        }
        return result;
    }

    /**
     * 取整数参数。
     *
     * @param args     入参。
     * @param key      键。
     * @param fallback 缺省值。
     * @param min      最小值。
     * @param max      最大值。
     * @return 参数值。
     */
    public static int integer(Map<String, Object> args, String key, int fallback, int min, int max) {
        Object raw = args.get(key);
        if (raw == null) {
            return fallback;
        }
        if (!(raw instanceof Number)) {
            throw new IllegalArgumentException(key + " must be an integer");
        }
        double value = ((Number) raw).doubleValue();
        if (!Double.isFinite(value) || value != Math.rint(value) || value < min || value > max) {
            throw new IllegalArgumentException(key + " must be an integer between " + min + " and " + max);
        }
        return (int) value;
    }
}

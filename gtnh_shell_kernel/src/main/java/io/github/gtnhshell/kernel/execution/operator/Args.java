package io.github.gtnhshell.kernel.execution.operator;

import com.google.gson.JsonObject;

/**
 * 读请求参数的小抄本：四个操作器共用一套规矩。
 *
 * <p>
 * 空串当没填：缺失、为 null、类型不对、空串都走缺省或 null，不抛异常。
 */
public final class Args {

    /** 原始参数。 */
    private final JsonObject args;

    private Args(JsonObject args) {
        this.args = args;
    }

    /**
     * 包一层参数。
     *
     * @param args 原始参数，为 null 时当空对象
     * @return 小抄本
     */
    public static Args of(JsonObject args) {
        return new Args(args == null ? new JsonObject() : args);
    }

    /**
     * 取字符串参数。
     *
     * @param name     参数名
     * @param fallback 缺省值，空串也走它
     * @return 参数值
     */
    public String string(String name, String fallback) {
        if (args == null || !args.has(name)
            || args.get(name)
                .isJsonNull()) {
            return fallback;
        }
        try {
            String value = args.get(name)
                .getAsString();
            return value == null || value.isEmpty() ? fallback : value;
        } catch (RuntimeException e) {
            return fallback;
        }
    }

    /**
     * 取字符串参数，空串当没有。
     *
     * @param name 参数名
     * @return 参数值，缺失或空串时为 null
     */
    public String stringOrNull(String name) {
        if (args == null || !args.has(name)
            || args.get(name)
                .isJsonNull()) {
            return null;
        }
        try {
            String value = args.get(name)
                .getAsString();
            return value == null || value.isEmpty() ? null : value;
        } catch (RuntimeException e) {
            return null;
        }
    }

    /**
     * 取布尔参数。
     *
     * @param name 参数名
     * @return 参数值，缺省或类型不对时为 null
     */
    public Boolean bool(String name) {
        if (args == null || !args.has(name)
            || args.get(name)
                .isJsonNull()) {
            return null;
        }
        try {
            return args.get(name)
                .getAsBoolean();
        } catch (RuntimeException e) {
            return null;
        }
    }

    /**
     * 取整数参数。
     *
     * @param name 参数名
     * @return 参数值，缺省或类型不对时为 null
     */
    public Integer integer(String name) {
        if (args == null || !args.has(name)
            || args.get(name)
                .isJsonNull()) {
            return null;
        }
        try {
            return args.get(name)
                .getAsInt();
        } catch (RuntimeException e) {
            return null;
        }
    }

    /**
     * 取长整数参数。
     *
     * @param name 参数名
     * @return 参数值，缺省或类型不对时为 null
     */
    public Long longValue(String name) {
        if (args == null || !args.has(name)
            || args.get(name)
                .isJsonNull()) {
            return null;
        }
        try {
            return args.get(name)
                .getAsLong();
        } catch (RuntimeException e) {
            return null;
        }
    }

    /**
     * 空串判断。
     *
     * @param value 文本
     * @return 为 null 或空串时为 true
     */
    public static boolean isEmpty(String value) {
        return value == null || value.isEmpty();
    }
}

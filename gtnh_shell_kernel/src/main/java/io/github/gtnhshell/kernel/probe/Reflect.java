package io.github.gtnhshell.kernel.probe;

import java.lang.reflect.Field;

/**
 * 反射读字段的唯一入口。
 *
 * <p>
 * GT 的运行态字段大多是 protected，只能反射读。把反射集中在这里有两个理由：一是读不到时
 * 统一返回 null，由上层写成 "unknown"，绝不静默当成「没有」；二是 GT 升级改名时只需要改
 * 一处的调用方就能看出来，不会散落在十几个读取器里各写一遍。
 */
public final class Reflect {

    private Reflect() {}

    /**
     * 读一个字段，沿父类链查找。
     *
     * @param target 目标对象，可为 null
     * @param name   字段名
     * @return 字段值；读不到时为 null
     */
    public static Object field(Object target, String name) {
        if (target == null || name == null) {
            return null;
        }
        Class<?> type = target.getClass();
        while (type != null && type != Object.class) {
            try {
                Field field = type.getDeclaredField(name);
                field.setAccessible(true);
                return field.get(target);
            } catch (NoSuchFieldException e) {
                type = type.getSuperclass();
            } catch (Throwable ignored) {
                return null;
            }
        }
        return null;
    }

    /**
     * 读整型字段。
     *
     * @param target 目标对象
     * @param name   字段名
     * @return 值；读不到时为 null
     */
    public static Integer intField(Object target, String name) {
        Object value = field(target, name);
        return value instanceof Number ? ((Number) value).intValue() : null;
    }

    /**
     * 读长整型字段。
     *
     * @param target 目标对象
     * @param name   字段名
     * @return 值；读不到时为 null
     */
    public static Long longField(Object target, String name) {
        Object value = field(target, name);
        return value instanceof Number ? ((Number) value).longValue() : null;
    }

    /**
     * 读布尔字段。
     *
     * @param target 目标对象
     * @param name   字段名
     * @return 值；读不到时为 null
     */
    public static Boolean boolField(Object target, String name) {
        Object value = field(target, name);
        return value instanceof Boolean ? (Boolean) value : null;
    }

    /**
     * 读字符串字段。
     *
     * @param target 目标对象
     * @param name   字段名
     * @return 值；读不到时为 null
     */
    public static String stringField(Object target, String name) {
        Object value = field(target, name);
        return value instanceof String ? (String) value : null;
    }

    /**
     * 调一个无参方法，主要用来读 GT 的计算结果。
     *
     * @param target 目标对象
     * @param name   方法名
     * @return 返回值；方法不存在或出错时为 null
     */
    public static Object call(Object target, String name) {
        if (target == null) {
            return null;
        }
        Class<?> type = target.getClass();
        while (type != null && type != Object.class) {
            try {
                java.lang.reflect.Method method = type.getDeclaredMethod(name);
                method.setAccessible(true);
                return method.invoke(target);
            } catch (NoSuchMethodException e) {
                type = type.getSuperclass();
            } catch (Throwable ignored) {
                return null;
            }
        }
        return null;
    }
}

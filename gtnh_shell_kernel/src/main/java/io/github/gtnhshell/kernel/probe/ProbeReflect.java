package io.github.gtnhshell.kernel.probe;

/**
 * 探针用的反射助手：沿父类链找字段，读不到就返回 null，绝不因此报错。
 *
 * <p>
 * GT 的不少开关是 protected 字段而不是公开访问器（例如机器到底有没有进料罐、产物罐），只能反射读。
 */
public final class ProbeReflect {

    private ProbeReflect() {}

    /**
     * 读一个布尔字段。
     *
     * @param target 目标对象
     * @param name   字段名
     * @return 字段值；读不到时为 null
     */
    public static Boolean booleanField(Object target, String name) {
        Class<?> type = target.getClass();
        while (type != null && type != Object.class) {
            try {
                java.lang.reflect.Field field = type.getDeclaredField(name);
                field.setAccessible(true);
                return field.getBoolean(target);
            } catch (NoSuchFieldException e) {
                type = type.getSuperclass();
            } catch (ReflectiveOperationException | RuntimeException e) {
                return null;
            }
        }
        return null;
    }

    /**
     * 读一个对象字段。
     *
     * @param target 目标对象
     * @param name   字段名
     * @return 字段值；读不到时为 null
     */
    public static Object objectField(Object target, String name) {
        Class<?> type = target.getClass();
        while (type != null && type != Object.class) {
            try {
                java.lang.reflect.Field field = type.getDeclaredField(name);
                field.setAccessible(true);
                return field.get(target);
            } catch (NoSuchFieldException e) {
                type = type.getSuperclass();
            } catch (ReflectiveOperationException | RuntimeException e) {
                return null;
            }
        }
        return null;
    }
}

package io.github.gtnhshell.mcp.lookup;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * 把结果表里带翻译键的名字换成本地语言。
 *
 * <p>
 * 内核在服务端执行，它给的 {@code name} 用的是服务端语言；专用服固定英文，所以内核会额外带
 * {@code nameKey}。本类按约定「同一个对象里 nameKey 与 name 成对」把 name 重翻一遍。
 *
 * <p>
 * 翻译函数由调用方注入，本类不引用任何游戏类，因此可以在 JUnit 里直接测；生产环境传
 * {@code StatCollector::translateToLocal}。
 *
 * <p>
 * 翻不出来时保留原来的 name：GT 的仓室翻译键经常没有词条，直接翻会把键名原样吐出来，
 * 那是比英文更难看的回归。
 * </p>
 *
 * <p>
 * 新内核的机器名按当前类型、结构、序号和配方供电能力现算（如 {@code 卷板机-1-HV}），
 * 不是旧翻译键对应的显示名，因此带机器身份且不是普通非机器方块的对象保留 name 不动。
 */
public final class Localizer {

    /** 显示名字段。 */
    private static final String NAME = "name";

    /** 翻译键字段。 */
    private static final String NAME_KEY = "nameKey";

    private Localizer() {}

    /**
     * 复制一张结果表，并把其中的名字翻成本地语言。
     *
     * @param result    内核返回的结果表
     * @param translate 翻译函数：翻译键到本地文本
     * @return 新的结果表；入参为 null 时返回 null
     */
    public static Map<String, Object> apply(Map<String, Object> result, Function<String, String> translate) {
        if (result == null) {
            return null;
        }
        Object copied = copy(result, translate);
        @SuppressWarnings("unchecked")
        Map<String, Object> localized = (Map<String, Object>) copied;
        return localized;
    }

    /** 递归复制并翻译。 */
    private static Object copy(Object value, Function<String, String> translate) {
        if (value instanceof Map<?, ?>) {
            Map<String, Object> out = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : ((Map<?, ?>) value).entrySet()) {
                out.put(String.valueOf(entry.getKey()), copy(entry.getValue(), translate));
            }
            localizeName(out, translate);
            return out;
        }
        if (value instanceof List<?>) {
            List<Object> out = new ArrayList<>();
            for (Object item : (List<?>) value) {
                out.add(copy(item, translate));
            }
            return out;
        }
        return value;
    }

    /**
     * 一个对象内部的翻译：只认同一对象里的 nameKey，不跨层查找。
     *
     * @param object    已经复制好的对象
     * @param translate 翻译函数
     */
    private static void localizeName(Map<String, Object> object, Function<String, String> translate) {
        if (hasComputedMachineName(object)) {
            return;
        }
        Object rawKey = object.get(NAME_KEY);
        Object rawName = object.get(NAME);
        if (!(rawKey instanceof String) || !(rawName instanceof String)) {
            return;
        }
        String key = (String) rawKey;
        if (key.isEmpty()) {
            return;
        }
        String translated = translate.apply(key);
        if (translated == null || translated.isEmpty() || translated.equals(key)) {
            return;
        }
        object.put(NAME, translated);
    }

    /**
     * 是否是新内核现算名字的机器项。
     *
     * <p>
     * 机器项带 machineType 且 tier 不是非机器的 none；普通容器也会带 machineType 但 tier 为 none，
     * 仍按旧规则用 nameKey 本地化。
     * </p>
     *
     * @param object 已复制的对象
     * @return 应保留现算机器名时返回 true
     */
    private static boolean hasComputedMachineName(Map<String, Object> object) {
        return object.containsKey("machineType") && !"none".equals(object.get("tier"));
    }
}

package io.github.gtnhshell.mcp.bridge;

import java.util.List;
import java.util.Set;

/**
 * 搬运目标颜色可选名，与内核和共享契约用例保持一致。
 *
 * <p>
 * 只接受规范小写名。省略颜色与显式传 {@code uncolored} 语义不同：前者在明确给出仓槽时允许选中染色仓，
 * 后者只匹配未染色仓。
 * </p>
 */
public final class MoveColors {

    /** 未染色仓的规范名。 */
    public static final String UNCOLORED = "uncolored";

    /** 合法颜色名列表，保持稳定顺序供工具参数说明展示。 */
    private static final List<String> NAMES = List.of(
        "white",
        "orange",
        "magenta",
        "light_blue",
        "yellow",
        "lime",
        "pink",
        "gray",
        "light_gray",
        "cyan",
        "purple",
        "blue",
        "brown",
        "green",
        "red",
        "black",
        UNCOLORED);

    /** 便于常数时间校验的不可变集合。 */
    private static final Set<String> VALID = Set.copyOf(NAMES);

    private MoveColors() {}

    /**
     * 判断颜色名是否是契约允许的规范名。
     *
     * @param color 待校验的颜色名，可为 null
     * @return 是合法规范名时返回 true
     */
    public static boolean valid(String color) {
        return color != null && VALID.contains(color);
    }

    /**
     * 取全部合法颜色名。
     *
     * @return 不可变的颜色名列表
     */
    public static List<String> names() {
        return NAMES;
    }
}

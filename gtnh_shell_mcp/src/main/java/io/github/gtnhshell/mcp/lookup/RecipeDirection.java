package io.github.gtnhshell.mcp.lookup;

/**
 * 查询方向：配方（怎么来）与用途（用来做什么）。
 *
 * <p>
 * 两个方向走 NEI 的不同入口，但分组、机器折叠与物化流程完全一致。
 * </p>
 */
public enum RecipeDirection {

    /** 这个物品由什么做出来，对应玩家按 R。 */
    RECIPES,

    /** 这个物品用来做什么，对应玩家按 U。 */
    USAGES
}

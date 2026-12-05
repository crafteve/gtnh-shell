package io.github.gtnhshell.mcp.lookup;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.item.ItemStack;

import codechicken.nei.PositionedStack;

/**
 * 机器列表折叠：GT 小机器按 unlocalizedName 去掉 .tier.NN 后合并，合成类不列机器。
 *
 * <p>
 * 依据 docs/草稿纸/03-配方类型与机器折叠探针.md：不同电压的同一类机器显示名可能完全不同
 * （Alloy Smelter 与 Alloy Integrator），只有 unlocalizedName 稳定。
 * </p>
 */
public final class MachineFolding {

    /** 合成类配方类型：列机器没有意义。 */
    private static final String[] CRAFTING_TYPES = { "crafting", "crafting2x2" };

    /** 工具类不实例化。 */
    private MachineFolding() {}

    /**
     * 折叠一个配方类型的机器列表。
     *
     * @param type      配方类型 id。
     * @param catalysts NEI 催化剂机器。
     * @return 折叠后的机器条目：id 为 unlocalizedName 基础串，name 取该组第一台机器的显示名。
     */
    public static List<Map<String, Object>> fold(String type, List<PositionedStack> catalysts) {
        if (isCrafting(type) || catalysts == null || catalysts.isEmpty()) return new ArrayList<>();
        Map<String, Map<String, Object>> byKey = new LinkedHashMap<>();
        for (PositionedStack catalyst : catalysts) {
            ItemStack stack = catalyst == null ? null : catalyst.item;
            if (stack == null || stack.getItem() == null) continue;
            String unlocalized = String.valueOf(stack.getUnlocalizedName());
            String key = unlocalized.replaceAll("\\.tier\\.[0-9]+$", "");
            if (byKey.containsKey(key)) continue;
            Map<String, Object> machine = new LinkedHashMap<>();
            machine.put("id", key);
            machine.put("name", stack.getDisplayName());
            byKey.put(key, machine);
        }
        return new ArrayList<>(byKey.values());
    }

    /**
     * 是否为合成类配方。
     *
     * @param type 配方类型 id。
     * @return 是合成类返回 true。
     */
    private static boolean isCrafting(String type) {
        if (type == null) return false;
        for (String crafting : CRAFTING_TYPES) {
            if (crafting.equals(type)) return true;
        }
        return false;
    }
}

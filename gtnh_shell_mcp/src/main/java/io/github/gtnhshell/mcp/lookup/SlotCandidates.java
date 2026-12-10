package io.github.gtnhshell.mcp.lookup;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

/**
 * 配方槽位候选的归并逻辑：同 key 只保留第一次出现，顺序不变。
 *
 * <p>
 * NEI 的 PositionedStack.items 常把「同 id:meta、只有 NBT 不同」的物品列成一大串（实测最多 662 个），
 * 而 NEI 判「包含」用的是 areStacksSameTypeCrafting（同 id:meta 任意 NBT 视为同一物品）。
 * 所以对外只按 id:meta 归并：key 由调用方给（配方里是「注册名:meta」），本类不依赖 Minecraft。
 * </p>
 */
final class SlotCandidates {

    /** 工具类不实例化。 */
    private SlotCandidates() {}

    /**
     * 取每个 key 第一次出现的下标。
     *
     * @param keys 按原顺序排列的候选 key。
     * @return 首次出现的下标；key 列表为空返回空表。
     */
    static List<Integer> firstOccurrences(List<String> keys) {
        List<Integer> indexes = new ArrayList<>();
        if (keys == null || keys.isEmpty()) return indexes;
        LinkedHashSet<String> seen = new LinkedHashSet<>();
        for (int index = 0; index < keys.size(); index++) {
            if (seen.add(keys.get(index))) indexes.add(index);
        }
        return indexes;
    }
}

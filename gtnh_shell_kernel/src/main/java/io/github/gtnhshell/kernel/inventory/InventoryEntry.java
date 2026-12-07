package io.github.gtnhshell.kernel.inventory;

import java.util.List;

/**
 * 一条库存记录：某个来源里有这么一样东西。
 *
 * @param id    契约 id，物品 {@code item:<注册名>:<meta>}，流体 {@code fluid:<注册名>}
 * @param name  显示名，按当前语言给出
 * @param count 数量；流体按 mB 计
 * @param nbt   NBT token；没有 NBT 或未开启时为 null
 * @param slots 槽位明细；合并视图下为空列表
 */
public record InventoryEntry(String id, String name, long count, String nbt, List<SlotAmount> slots) {

    /**
     * 一个槽里的数量。
     *
     * @param slot  槽号，物品为数字字符串，流体为 t 加罐下标
     * @param count 该槽数量
     */
    public record SlotAmount(String slot, long count) {}
}

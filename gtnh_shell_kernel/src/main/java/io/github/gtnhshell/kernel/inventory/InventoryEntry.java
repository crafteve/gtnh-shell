package io.github.gtnhshell.kernel.inventory;

import java.util.List;

/**
 * 一条库存记录：某个来源里有这么一样东西。
 *
 * <p>
 * 名字刻意与通道无关：{@code amount} 是件数或毫桶，{@code parts} 是它散在哪些位置。投影层再按
 * 物品 / 流体翻译成 {@code count}+{@code slots} 与 {@code amount}+{@code tanks}。内部不跟着通道
 * 改名字，是为了避免「slot 里装罐号」这种语义错位。
 *
 * @param id     契约 id，物品 {@code item:<注册名>:<meta>}，流体 {@code fluid:<注册名>}
 * @param name   显示名，按当前语言给出
 * @param amount 数量；物品按件、流体按 mB
 * @param nbt    NBT token；没有 NBT 或未开启时为 null
 * @param parts  位置明细；合并视图下为空列表
 */
public record InventoryEntry(String id, String name, long amount, String nbt, List<Part> parts) {

    /**
     * 一个位置上的数量。
     *
     * @param key    位置键，物品如 3 或 h-8f3a:0，流体如 h-8f3a:t0
     * @param amount 该位置的件数或毫桶
     */
    public record Part(String key, long amount) {}
}

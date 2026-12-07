package io.github.gtnhshell.kernel.inventory;

import java.util.List;

/**
 * 一个库存来源：某个箱子、某台机器、或 ME 网络。
 *
 * <p>
 * 名字按当前语言给出；{@code loaded} 为 false 表示方块还在绑定表里，但所在区块没加载或方块
 * 已被拆——这与「确实是空的」必须分开，否则调用方会把「读不到」当成「没有」。
 *
 * @param id     来源 id，绑定方块为 b-xxxxxxxx，ME 网络为 ae
 * @param name   显示名
 * @param loaded 是否读得到
 * @param items  物品条目，已按规则合并
 * @param fluids 流体条目
 */
public record InventorySource(String id, String name, boolean loaded, List<InventoryEntry> items,
    List<InventoryEntry> fluids) {

    /**
     * 物品种类数。
     *
     * @return 条目数
     */
    public int itemKinds() {
        return items.size();
    }

    /**
     * 物品总件数。
     *
     * @return 求和
     */
    public long itemCount() {
        long total = 0;
        for (InventoryEntry entry : items) {
            total += entry.amount();
        }
        return total;
    }

    /**
     * 流体种类数。
     *
     * @return 条目数
     */
    public int fluidKinds() {
        return fluids.size();
    }

    /**
     * 流体总量，按 mB 计。
     *
     * @return 求和
     */
    public long fluidAmount() {
        long total = 0;
        for (InventoryEntry entry : fluids) {
            total += entry.amount();
        }
        return total;
    }
}

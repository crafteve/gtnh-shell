package io.github.gtnhshell.kernel.inventory;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.Content;

/**
 * 把一坨槽位内容按物品聚合，得到「什么有多少」。
 *
 * <p>
 * 纯函数：输入是快照层的数据（槽位内容），输出是库存条目，不碰世界也不碰游戏对象，可直接单测。
 *
 * <p>
 * 合并规则：
 * <ul>
 * <li>{@code merge} 为 true：同一物品散在多格，只报总数，不带槽位明细。</li>
 * <li>{@code merge} 为 false：同一物品仍是一条，但带 {@code slots}，能看出「64 在 4 槽、36 在 5 槽」。</li>
 * <li>{@code nbt} 为 true：同一 id 但 NBT 不同的拆成独立条目；关闭时全部合并（多数合成忽略 NBT）。</li>
 * </ul>
 */
public final class SlotAggregator {

    private SlotAggregator() {}

    /**
     * 聚合一段槽位内容。
     *
     * @param contents   槽号到内容的映射
     * @param merge      是否合并同名物品
     * @param nbt        是否按 NBT 拆组
     * @param slotPrefix 槽号前缀，多方块用 hatch 名区分不同仓；传空串表示不加
     * @return 条目列表，按首次出现顺序
     */
    public static List<InventoryEntry> fold(Map<String, Content> contents, boolean merge, boolean nbt,
        String slotPrefix) {
        if (contents == null || contents.isEmpty()) {
            return List.of();
        }
        String prefix = slotPrefix == null ? "" : slotPrefix;
        Map<String, Draft> drafts = new LinkedHashMap<>();
        for (Map.Entry<String, Content> entry : contents.entrySet()) {
            Content content = entry.getValue();
            if (content == null) {
                continue;
            }
            String id = content.itemId() != null ? content.itemId() : content.fluidId();
            if (id == null || id.isEmpty()) {
                continue;
            }
            long amount = content.count() != null ? content.count() : content.amount() != null ? content.amount() : 0L;
            if (amount <= 0) {
                continue;
            }
            String token = nbt ? content.nbt() : null;
            String key = id + "|" + (token == null ? "" : token);
            Draft draft = drafts.get(key);
            if (draft == null) {
                String name = content.itemName() != null ? content.itemName() : content.fluidName();
                draft = new Draft(id, name, token);
                drafts.put(key, draft);
            }
            draft.count += amount;
            if (!merge) {
                draft.slots.add(new InventoryEntry.SlotAmount(prefix + entry.getKey(), amount));
            }
        }
        List<InventoryEntry> result = new ArrayList<>(drafts.size());
        for (Draft draft : drafts.values()) {
            result.add(new InventoryEntry(draft.id, draft.name, draft.count, draft.nbt, List.copyOf(draft.slots)));
        }
        return result;
    }

    /** 聚合过程中的可变暂存。 */
    private static final class Draft {

        private final String id;

        private final String name;

        private final String nbt;

        private final List<InventoryEntry.SlotAmount> slots = new ArrayList<>();

        private long count;

        private Draft(String id, String name, String nbt) {
            this.id = id;
            this.name = name;
            this.nbt = nbt;
        }
    }
}

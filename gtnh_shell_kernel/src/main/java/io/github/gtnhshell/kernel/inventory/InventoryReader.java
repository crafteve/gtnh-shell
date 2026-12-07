package io.github.gtnhshell.kernel.inventory;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import io.github.gtnhshell.kernel.console.ConsoleRegistry;
import io.github.gtnhshell.kernel.console.NamedBinding;
import io.github.gtnhshell.kernel.console.TileConsole;
import io.github.gtnhshell.kernel.probe.BlockReader;
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot;
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.Content;
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.Hatch;

/**
 * 把绑定表里的方块一个个读成库存来源。
 *
 * <p>
 * 分片推进：每次 {@link #step} 只处理固定数量的来源，剩下的留给下一 tick。200 个绑定的存档
 * 并不罕见，一口气读完会顶穿单控制台的 tick 预算。
 *
 * <p>
 * 读取复用探针那一层：{@link BlockReader} 已经知道「哪些槽算库存」（容器的全部槽、单方块机器的
 * 输入与输出、多方块各仓的内容），这里只做两件事——把多方块的仓拼起来，再交给
 * {@link SlotAggregator} 聚合。
 */
public final class InventoryReader {

    /** 每次推进处理的来源数。 */
    private static final int SLICE = 8;

    /** 控制台令牌。 */
    private final String consoleId;

    /** 是否合并同名物品。 */
    private final boolean merge;

    /** 是否按 NBT 拆组。 */
    private final boolean nbt;

    /** 待读的来源。 */
    private final List<NamedBinding> pending = new ArrayList<>();

    /** 已读出的来源。 */
    private final List<InventorySource> sources = new ArrayList<>();

    /** 读世界的游标。 */
    private int cursor;

    /** 失败码，非空表示这次读取作废。 */
    private String failureCode;

    /**
     * 构造。
     *
     * @param consoleId 控制台令牌
     * @param target    all / bindings / 单个绑定 id
     * @param merge     是否合并同名物品
     * @param nbt       是否按 NBT 拆组
     */
    public InventoryReader(String consoleId, String target, boolean merge, boolean nbt) {
        this.consoleId = consoleId;
        this.merge = merge;
        this.nbt = nbt;
        TileConsole console = ConsoleRegistry.find(consoleId);
        if (console == null) {
            failureCode = "console_not_loaded";
            return;
        }
        List<NamedBinding> all = console.namedBindings();
        if (target == null || target.isEmpty() || "all".equals(target) || "bindings".equals(target)) {
            pending.addAll(all);
        } else {
            for (NamedBinding binding : all) {
                if (binding.id()
                    .equals(target)) {
                    pending.add(binding);
                }
            }
            if (pending.isEmpty()) {
                failureCode = "bad_target";
            }
        }
    }

    /**
     * 失败码。
     *
     * @return 失败码；正常时为 null
     */
    public String failureCode() {
        return failureCode;
    }

    /**
     * 还有没有没读完的来源。
     *
     * @return 还有为 true
     */
    public boolean hasMore() {
        return failureCode == null && cursor < pending.size();
    }

    /**
     * 推进一片。
     *
     * @return 全部读完为 true
     */
    public boolean step() {
        if (failureCode != null) {
            return true;
        }
        TileConsole console = ConsoleRegistry.find(consoleId);
        if (console == null) {
            failureCode = "console_not_loaded";
            return true;
        }
        World world = console.getWorldObj();
        if (world == null) {
            failureCode = "console_not_loaded";
            return true;
        }
        int processed = 0;
        while (cursor < pending.size() && processed < SLICE) {
            sources.add(read(world, pending.get(cursor)));
            cursor++;
            processed++;
        }
        return cursor >= pending.size();
    }

    /**
     * 已读出的来源，按绑定顺序。
     *
     * @return 来源列表
     */
    public List<InventorySource> sources() {
        return sources;
    }

    /** 读一个来源。 */
    private InventorySource read(World world, NamedBinding binding) {
        TileEntity tile = world.getTileEntity(binding.x(), binding.y(), binding.z());
        if (tile == null) {
            return new InventorySource(binding.id(), binding.name(), false, List.of(), List.of());
        }
        BlockSnapshot snapshot = BlockReader
            .read(tile, binding.id(), binding.name(), binding.dim(), binding.x(), binding.y(), binding.z());
        List<InventoryEntry> entries = entriesOf(snapshot);
        List<InventoryEntry> items = new ArrayList<>();
        List<InventoryEntry> fluids = new ArrayList<>();
        for (InventoryEntry entry : entries) {
            if (entry.id()
                .startsWith("fluid:")) {
                fluids.add(entry);
            } else {
                items.add(entry);
            }
        }
        return new InventorySource(binding.id(), binding.name(), true, items, fluids);
    }

    /** 主方块内容与各仓内容合在一起聚合。 */
    private List<InventoryEntry> entriesOf(BlockSnapshot snapshot) {
        Map<String, Content> merged = new LinkedHashMap<>();
        if (snapshot.contents() != null) {
            merged.putAll(snapshot.contents());
        }
        if (snapshot.hatches() != null) {
            int index = 0;
            for (Hatch hatch : snapshot.hatches()) {
                if (hatch.contents() == null) {
                    index++;
                    continue;
                }
                String prefix = "h" + index + ":";
                for (Map.Entry<String, Content> entry : hatch.contents()
                    .entrySet()) {
                    merged.put(prefix + entry.getKey(), entry.getValue());
                }
                index++;
            }
        }
        return SlotAggregator.fold(merged, merge, nbt, "");
    }
}

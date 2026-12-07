package io.github.gtnhshell.kernel.inventory;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import io.github.gtnhshell.kernel.ae.AeStorageReader;
import io.github.gtnhshell.kernel.console.ConsoleRegistry;
import io.github.gtnhshell.kernel.console.NamedBinding;
import io.github.gtnhshell.kernel.console.TileConsole;
import io.github.gtnhshell.kernel.probe.BlockReader;
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot;
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.Content;
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.Hatch;

/**
 * 把绑定表里的方块与 ME 网络读成库存来源。
 *
 * <p>
 * 分片推进：每次 {@link #step} 只处理固定数量的来源，剩下的留给下一 tick。200 个绑定的存档
 * 并不罕见，一口气读完会顶穿单控制台的 tick 预算。
 *
 * <p>
 * 读取复用探针那一层：{@link BlockReader} 已经知道「哪些槽算库存」（容器的全部槽、单方块机器的
 * 输入与输出、多方块各仓的内容），这里只做两件事——把多方块的仓拼起来，再交给
 * {@link SlotAggregator} 聚合。
 *
 * <p>
 * ME 网络是可选来源：目标包含它但节点不活跃时不算失败，只在 {@link #warnings()} 里记一笔；
 * 目标只要 ME 网络时才报 {@code ae_offline}。
 */
public final class InventoryReader {

    /** 每次推进处理的来源数。 */
    private static final int SLICE = 8;

    /** 非致命提示：有绑定在别的维度。 */
    private static final String WARNING_DIMENSION = "dimension_mismatch";

    /** 非致命提示：有绑定的区块没加载。 */
    private static final String WARNING_UNLOADED = "unloaded";

    /** 控制台令牌。 */
    private final String consoleId;

    /** 是否合并同名物品。 */
    private final boolean merge;

    /** 是否按 NBT 拆组。 */
    private final boolean nbt;

    /** 是否要读 ME 网络。 */
    private final boolean withAe;

    /** 待读的绑定来源。 */
    private final List<NamedBinding> pending = new ArrayList<>();

    /** 已读出的绑定来源。 */
    private final List<InventorySource> sources = new ArrayList<>();

    /** 非致命提示。 */
    private final List<String> warnings = new ArrayList<>();

    /** 读世界的游标。 */
    private int cursor;

    /** ME 网络读过没有。 */
    private boolean aeDone;

    /** ME 网络来源；离线时为 null。 */
    private InventorySource aeSource;

    /** 失败码，非空表示这次读取作废。 */
    private String failureCode;

    /**
     * 构造。
     *
     * @param consoleId 控制台令牌
     * @param target    all / bindings / ae / 单个绑定 id
     * @param merge     是否合并同名物品
     * @param nbt       是否按 NBT 拆组
     */
    public InventoryReader(String consoleId, String target, boolean merge, boolean nbt) {
        this.consoleId = consoleId;
        this.merge = merge;
        this.nbt = nbt;
        String normalized = target == null || target.isEmpty() ? "all" : target;
        this.withAe = "all".equals(normalized) || "ae".equals(normalized);
        TileConsole console = ConsoleRegistry.find(consoleId);
        if (console == null) {
            failureCode = "console_not_loaded";
            return;
        }
        if (!"ae".equals(normalized)) {
            List<NamedBinding> all = console.namedBindings();
            if ("all".equals(normalized) || "bindings".equals(normalized)) {
                pending.addAll(all);
            } else {
                for (NamedBinding binding : all) {
                    if (binding.id()
                        .equals(normalized)) {
                        pending.add(binding);
                    }
                }
                if (pending.isEmpty()) {
                    failureCode = "bad_target";
                } else if (!sameDimension(console, pending.get(0))) {
                    failureCode = "dimension_mismatch";
                }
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
     * 非致命提示，如 {@code ae_offline}。
     *
     * @return 提示列表
     */
    public List<String> warnings() {
        return warnings;
    }

    /**
     * 还有没有没读完的来源。
     *
     * @return 还有为 true
     */
    public boolean hasMore() {
        if (failureCode != null) {
            return false;
        }
        boolean aePending = withAe && !aeDone;
        return aePending || cursor < pending.size();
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
        if (withAe && !aeDone) {
            aeDone = true;
            aeSource = AeStorageReader.read(console.grid(), nbt);
            if (aeSource == null) {
                warn("ae_offline");
                if (pending.isEmpty()) {
                    failureCode = "ae_offline";
                    return true;
                }
            }
        }
        World world = console.getWorldObj();
        if (world == null) {
            failureCode = "console_not_loaded";
            return true;
        }
        int processed = 0;
        while (cursor < pending.size() && processed < SLICE) {
            NamedBinding binding = pending.get(cursor);
            if (!sameDimension(console, binding)) {
                // 维度不同时不能退回控制台所在世界去找同坐标的方块：那会读到别人的箱子。
                warn(WARNING_DIMENSION);
                sources.add(new InventorySource(binding.id(), binding.name(), false, List.of(), List.of()));
            } else if (!world.blockExists(binding.x(), binding.y(), binding.z())) {
                // 区块没加载时直接放弃，不让一次查询顺手把区块加载起来。
                warn(WARNING_UNLOADED);
                sources.add(new InventorySource(binding.id(), binding.name(), false, List.of(), List.of()));
            } else {
                sources.add(read(world, binding));
            }
            cursor++;
            processed++;
        }
        return !hasMore();
    }

    /**
     * 全部来源：ME 网络在前，绑定按插入顺序。
     *
     * @return 来源列表
     */
    public List<InventorySource> sources() {
        if (aeSource == null) {
            return sources;
        }
        List<InventorySource> all = new ArrayList<>(sources.size() + 1);
        all.add(aeSource);
        all.addAll(sources);
        return all;
    }

    /**
     * 绑定是否与控制台在同一维度。
     *
     * <p>
     * 不同维度时不能用控制台所在的世界去找同坐标的方块——那里可能站着另一个箱子，
     * 读出来的会是别人的库存。宁可报「读不到」。
     *
     * @param console 控制台
     * @param binding 绑定
     * @return 同维度为 true
     */
    private static boolean sameDimension(TileConsole console, NamedBinding binding) {
        World world = console.getWorldObj();
        return world != null && world.provider != null && world.provider.dimensionId == binding.dim();
    }

    /** 记一条非致命提示，同一码只记一次。 */
    private void warn(String code) {
        if (!warnings.contains(code)) {
            warnings.add(code);
        }
    }

    /** 读一个绑定来源。 */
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

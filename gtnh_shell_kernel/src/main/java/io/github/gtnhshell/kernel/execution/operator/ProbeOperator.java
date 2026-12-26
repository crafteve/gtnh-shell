package io.github.gtnhshell.kernel.execution.operator;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import com.google.gson.JsonObject;

import gregtech.api.interfaces.metatileentity.IMetaTileEntity;
import gregtech.api.metatileentity.implementations.MTEMultiBlockBase;
import io.github.gtnhshell.kernel.console.Binding;
import io.github.gtnhshell.kernel.console.ConsoleRegistry;
import io.github.gtnhshell.kernel.console.NamedBinding;
import io.github.gtnhshell.kernel.console.TileConsole;
import io.github.gtnhshell.kernel.identity.HatchIds;
import io.github.gtnhshell.kernel.identity.IdentityReader;
import io.github.gtnhshell.kernel.identity.NameBuilder;
import io.github.gtnhshell.kernel.probe.BlockFacts;
import io.github.gtnhshell.kernel.probe.BlockReader;
import io.github.gtnhshell.kernel.probe.HatchOrder;
import io.github.gtnhshell.kernel.probe.MachineEnvironmentReader;
import io.github.gtnhshell.kernel.probe.Reflect;
import io.github.gtnhshell.kernel.probe.json.SnapshotJson;
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot;
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.HatchPos;
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.HatchSharing;
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.SharedMachine;
import io.github.gtnhshell.kernel.probe.snapshot.ProbeDepth;
import io.github.gtnhshell.kernel.world.WorldFinder;

/**
 * 探一个方块：读成快照再投影成 JSON，一次推进就结束。
 *
 * <p>
 * 目标可以是绑定 id，也可以是显式坐标。按 id 探测时用绑定表里现算的名字；按坐标探测时
 * 名字直接取方块自己的身份——两种入口共用同一套采集与投影，不会出现两套口径。
 */
public final class ProbeOperator extends BaseOperator {

    /** 控制台令牌。 */
    private final String consoleId;

    /** 绑定 id；按坐标探测时为 null。 */
    private final String targetId;

    /** 目标坐标。 */
    private final int dim;

    /** 目标坐标。 */
    private final int x;

    /** 目标坐标。 */
    private final int y;

    /** 目标坐标。 */
    private final int z;

    /** 输出详细程度。 */
    private final ProbeDepth depth;

    private ProbeOperator(String consoleId, String targetId, int dim, int x, int y, int z, ProbeDepth depth) {
        this.consoleId = consoleId;
        this.targetId = targetId;
        this.dim = dim;
        this.x = x;
        this.y = y;
        this.z = z;
        this.depth = depth;
    }

    /**
     * 解析请求参数造一个操作器。
     *
     * @param consoleId 控制台令牌
     * @param args      请求参数
     * @return 操作器；参数不全时为 null，由路由层回 bad_argument
     */
    public static ProbeOperator of(String consoleId, JsonObject args) {
        Args values = Args.of(args);
        String targetId = values.stringOrNull("target");
        ProbeDepth depth = ProbeDepth.of(values.stringOrNull("depth"));
        if (!Args.isEmpty(targetId)) {
            return new ProbeOperator(consoleId, targetId, 0, 0, 0, 0, depth);
        }
        Integer dim = values.integer("dim");
        Integer x = values.integer("x");
        Integer y = values.integer("y");
        Integer z = values.integer("z");
        if (dim == null || x == null || y == null || z == null) {
            return null;
        }
        return new ProbeOperator(consoleId, null, dim, x, y, z, depth);
    }

    @Override
    public Outcome step() {
        TileConsole console = ConsoleRegistry.find(consoleId);
        if (console == null) {
            failureCode = "console_not_loaded";
            return Outcome.FAILED;
        }
        if (console.getWorldObj() == null) {
            failureCode = "console_not_loaded";
            return Outcome.FAILED;
        }
        Binding binding = null;
        int targetDim = dim;
        int targetX = x;
        int targetY = y;
        int targetZ = z;
        if (targetId != null) {
            binding = console.bindings()
                .byId(targetId);
            if (binding == null) {
                failureCode = "no_such_binding";
                return Outcome.FAILED;
            }
            targetDim = binding.dim();
            targetX = binding.x();
            targetY = binding.y();
            targetZ = binding.z();
        }
        World world = WorldFinder.find(targetDim);
        if (world == null || !world.blockExists(targetX, targetY, targetZ)) {
            failureCode = "unloaded";
            return Outcome.FAILED;
        }
        TileEntity tile = world.getTileEntity(targetX, targetY, targetZ);
        if (tile == null) {
            failureCode = "no_block";
            return Outcome.FAILED;
        }
        if (binding == null) {
            binding = console.bindings()
                .at(targetDim, targetX, targetY, targetZ);
        }
        String name = binding == null ? standaloneName(tile) : console.nameOf(binding);
        HatchSharing sharing = HatchSharing.NONE;
        if (BlockFacts.metaOf(tile) instanceof MTEMultiBlockBase) {
            sharing = sharingFor(console, targetId, targetDim, targetX, targetY, targetZ);
        }
        BlockSnapshot snapshot = BlockReader.read(tile, targetId, name, targetDim, targetX, targetY, targetZ, sharing);
        JsonObject json = SnapshotJson.objectOf(snapshot, depth);
        if (depth != ProbeDepth.SUMMARY) {
            MachineEnvironmentReader.append(json, tile);
        }
        payload = json.toString();
        return Outcome.DONE;
    }

    /** 未绑定机器没有同组序号，按一台机器编名，普通容器仍沿用原显示名。 */
    private static String standaloneName(TileEntity tile) {
        var identity = IdentityReader.of(tile);
        IMetaTileEntity machine = BlockFacts.metaOf(tile);
        if (machine instanceof MTEMultiBlockBase
            || machine instanceof gregtech.api.metatileentity.implementations.MTEBasicMachine) {
            return NameBuilder.assign(List.of(identity))
                .get(0);
        }
        return identity.displayName();
    }

    /**
     * 核对本控制台绑定表里同维度的其他机器是否与目标共用仓。
     *
     * <p>
     * 只读已经加载的世界与区块，不加载区块或维度，也不按权限过滤。未加载、方块缺失与未成形控制器无法
     * 确认是否共用仓，记入覆盖缺口；正常非多方块机器核对后不算缺口。
     */
    private static HatchSharing sharingFor(TileConsole console, String targetId, int targetDim, int targetX,
        int targetY, int targetZ) {
        Map<String, String> names = new HashMap<>();
        for (NamedBinding named : console.namedBindings()) {
            names.put(named.id(), named.name());
        }
        Map<HatchPos, List<SharedMachine>> sharedByHatch = new HashMap<>();
        List<String> incompleteIds = new ArrayList<>();
        int checkedBindings = 0;
        for (Binding binding : console.bindings()
            .all()) {
            if (binding.dim() != targetDim || isTarget(binding, targetId, targetX, targetY, targetZ)) {
                continue;
            }
            World world = WorldFinder.find(binding.dim());
            if (world == null || !world.blockExists(binding.x(), binding.y(), binding.z())) {
                incompleteIds.add(binding.id());
                continue;
            }
            TileEntity tile = world.getTileEntity(binding.x(), binding.y(), binding.z());
            if (tile == null) {
                incompleteIds.add(binding.id());
                continue;
            }
            IMetaTileEntity machine = BlockFacts.metaOf(tile);
            if (!(machine instanceof MTEMultiBlockBase)) {
                checkedBindings++;
                continue;
            }
            MTEMultiBlockBase other = (MTEMultiBlockBase) machine;
            if (!Boolean.TRUE.equals(Reflect.boolField(other, "mMachine"))) {
                incompleteIds.add(binding.id());
                continue;
            }
            try {
                String name = names.getOrDefault(binding.id(), binding.id());
                Map<HatchPos, List<SharedMachine>> found = new HashMap<>();
                for (HatchOrder.Group group : HatchOrder.groups(other)) {
                    if (group.hatches() == null) {
                        continue;
                    }
                    for (IMetaTileEntity entity : group.hatches()) {
                        if (entity == null) {
                            continue;
                        }
                        Object base = entity.getBaseMetaTileEntity();
                        if (!(base instanceof TileEntity hatchTile)) {
                            continue;
                        }
                        if (hatchTile.isInvalid() || hatchTile.getWorldObj() == null) {
                            continue;
                        }
                        int hatchX = hatchTile.xCoord;
                        int hatchY = hatchTile.yCoord;
                        int hatchZ = hatchTile.zCoord;
                        HatchPos pos = new HatchPos(hatchX, hatchY, hatchZ);
                        List<SharedMachine> entries = found.computeIfAbsent(pos, ignored -> new ArrayList<>());
                        SharedMachine entry = new SharedMachine(
                            binding.id(),
                            name,
                            HatchIds.of(hatchX, hatchY, hatchZ));
                        if (!entries.contains(entry)) {
                            entries.add(entry);
                        }
                    }
                }
                for (Map.Entry<HatchPos, List<SharedMachine>> foundEntry : found.entrySet()) {
                    List<SharedMachine> entries = sharedByHatch
                        .computeIfAbsent(foundEntry.getKey(), ignored -> new ArrayList<>());
                    for (SharedMachine entry : foundEntry.getValue()) {
                        if (!entries.contains(entry)) {
                            entries.add(entry);
                        }
                    }
                }
                checkedBindings++;
            } catch (RuntimeException e) {
                incompleteIds.add(binding.id());
            }
        }
        return new HatchSharing(sharedByHatch, checkedBindings, incompleteIds);
    }

    /** 是否就是本次探测的目标机器。 */
    private static boolean isTarget(Binding binding, String targetId, int x, int y, int z) {
        if (targetId != null && targetId.equals(binding.id())) {
            return true;
        }
        return binding.x() == x && binding.y() == y && binding.z() == z;
    }

}

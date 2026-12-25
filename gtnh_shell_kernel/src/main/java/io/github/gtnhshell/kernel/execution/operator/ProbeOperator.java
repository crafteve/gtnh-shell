package io.github.gtnhshell.kernel.execution.operator;

import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import com.google.gson.JsonObject;

import io.github.gtnhshell.kernel.console.Binding;
import io.github.gtnhshell.kernel.console.ConsoleRegistry;
import io.github.gtnhshell.kernel.console.TileConsole;
import io.github.gtnhshell.kernel.identity.IdentityReader;
import io.github.gtnhshell.kernel.probe.BlockReader;
import io.github.gtnhshell.kernel.probe.json.SnapshotJson;
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot;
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
        String name = binding == null ? IdentityReader.of(tile)
            .displayName() : console.nameOf(binding);
        BlockSnapshot snapshot = BlockReader.read(tile, targetId, name, targetDim, targetX, targetY, targetZ);
        payload = SnapshotJson.of(snapshot, depth);
        return Outcome.DONE;
    }

}

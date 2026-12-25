package io.github.gtnhshell.kernel.transfer;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.inventory.IInventory;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraftforge.fluids.IFluidHandler;

import io.github.gtnhshell.kernel.ae.ConsoleGrid;
import io.github.gtnhshell.kernel.console.Binding;
import io.github.gtnhshell.kernel.console.NamedBinding;
import io.github.gtnhshell.kernel.console.TileConsole;
import io.github.gtnhshell.kernel.world.WorldFinder;

/**
 * 搬运目标的解析：给一个控制台、一个来源与一个可选目标，给出这次能用的全部目标。
 *
 * <p>
 * 清场与值守收产物共用这一份：显式目标优先，省略时 ME 网络在前、绑定容器按绑定顺序兜底。
 * 目标合法性只在这里判——机器不能作目标、目标世界与区块必须已加载、必须能收东西——调用方不再各写一遍。
 * 每个绑定按自己记录的维度找世界，不要求与控制台同维度。
 */
public final class TargetPicker {

    /** ME 网络的保留 id。 */
    public static final String AE = "ae";

    private TargetPicker() {}

    /**
     * 一个可用目标，以及它能收哪些通道。
     *
     * @param id     目标 id
     * @param items  能否收物品
     * @param fluids 能否收流体
     */
    public record Target(String id, boolean items, boolean fluids) {}

    /**
     * 一次解析的结果。
     *
     * <p>
     * 失败时 {@code targets} 可能已经有内容：缺省规则里前几个候选是好的、后面才发现一个都不剩，
     * 这时仍然按失败处理，调用方不应使用这里的目标。
     *
     * @param targets     可用目标，按优先顺序
     * @param failureCode 失败码；成功时为 null
     */
    public record Resolved(List<Target> targets, String failureCode) {

        /**
         * 是否解析成功。
         *
         * @return 成功为 true
         */
        public boolean ok() {
            return failureCode == null;
        }
    }

    /**
     * 解析目标。
     *
     * @param console  控制台
     * @param sourceId 来源绑定 id，缺省规则里要跳过它自己
     * @param toId     显式目标 id 或 ae；null 表示按缺省规则选
     * @return 解析结果；失败码在结果里，不抛异常
     */
    public static Resolved resolve(TileConsole console, String sourceId, String toId) {
        List<Target> targets = new ArrayList<>();
        if (toId != null) {
            Target target = targetOf(console, toId);
            if (target == null) {
                return new Resolved(targets, "bad_target");
            }
            targets.add(target);
            return new Resolved(targets, null);
        }
        if (aeOnline(console)) {
            targets.add(new Target(AE, true, true));
        }
        for (NamedBinding named : console.namedBindings()) {
            if (named.id()
                .equals(sourceId)) {
                continue;
            }
            Target target = targetOf(console, named.id());
            if (target != null) {
                targets.add(target);
            }
        }
        return targets.isEmpty() ? new Resolved(targets, "no_target") : new Resolved(targets, null);
    }

    /** 解析一个候选目标；机器、目标世界或区块未加载、不是容器都返回 null。 */
    private static Target targetOf(TileConsole console, String id) {
        if (AE.equals(id)) {
            return new Target(AE, true, true);
        }
        Binding binding = console.bindings()
            .byId(id);
        if (binding == null) {
            return null;
        }
        World world = WorldFinder.find(binding.dim());
        if (world == null) {
            return null;
        }
        if (!world.blockExists(binding.x(), binding.y(), binding.z())) {
            return null;
        }
        TileEntity tile = world.getTileEntity(binding.x(), binding.y(), binding.z());
        if (tile == null) {
            return null;
        }
        if (MachineTarget.isMachine(MachineTarget.metaOf(tile))) {
            return null;
        }
        boolean items = tile instanceof IInventory;
        boolean fluids = tile instanceof IFluidHandler;
        if (!items && !fluids) {
            return null;
        }
        return new Target(id, items, fluids);
    }

    /** 控制台的 ME 网络是否在线。 */
    private static boolean aeOnline(TileConsole console) {
        ConsoleGrid grid = console.grid();
        return grid != null && grid.isOnline();
    }
}

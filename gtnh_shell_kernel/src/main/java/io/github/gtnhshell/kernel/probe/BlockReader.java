package io.github.gtnhshell.kernel.probe;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.inventory.IInventory;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.fluids.FluidTankInfo;

import gregtech.api.interfaces.metatileentity.IMetaTileEntity;
import gregtech.api.interfaces.tileentity.IGregTechTileEntity;
import gregtech.api.metatileentity.implementations.MTEBasicMachine;
import gregtech.api.metatileentity.implementations.MTEMultiBlockBase;
import io.github.gtnhshell.kernel.identity.BlockIdentity;
import io.github.gtnhshell.kernel.identity.IdentityReader;
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot;
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.BlockInfo;
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.Content;
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.HatchCoverage;
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.HatchSharing;
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.SlotGroup;
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.Slots;
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.Summary;
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.Target;
import io.github.gtnhshell.kernel.probe.snapshot.Coverage;

/**
 * 探针入口：把任意一个方块读成快照。
 *
 * <p>
 * 按方块的种类分派：多方块控制器、GT 单方块机器、普通容器。认不出的方块也照样给一份报告，
 * 只是 coverage 为 unknown——「我不知道」本身就是要如实报告的结果。
 */
public final class BlockReader {

    private BlockReader() {}

    /**
     * 读一个方块。
     *
     * @param tile 方块实体，可为 null
     * @param id   绑定 id，按坐标探测时可为 null
     * @param name 现算的显示名
     * @param dim  维度 id
     * @param x    方块坐标
     * @param y    方块坐标
     * @param z    方块坐标
     * @return 快照
     */
    public static BlockSnapshot read(TileEntity tile, String id, String name, int dim, int x, int y, int z) {
        return read(tile, id, name, dim, x, y, z, HatchSharing.NONE);
    }

    /**
     * 读一个方块，并附带已核对的共用仓范围。
     *
     * @param tile    方块实体，可为 null
     * @param id      绑定 id，按坐标探测时可为 null
     * @param name    现算的显示名
     * @param dim     维度 id
     * @param x       方块坐标
     * @param y       方块坐标
     * @param z       方块坐标
     * @param sharing 共用仓范围，可为 null
     * @return 快照
     */
    public static BlockSnapshot read(TileEntity tile, String id, String name, int dim, int x, int y, int z,
        HatchSharing sharing) {
        HatchSharing scope = sharing == null ? HatchSharing.NONE : sharing;
        BlockIdentity identity = IdentityReader.of(tile);
        BlockInfo block = new BlockInfo(identity.blockId(), identity.meta(), identity.teClass());
        IMetaTileEntity machine = machineOf(tile);
        boolean machineTarget = machine instanceof MTEMultiBlockBase || machine instanceof MTEBasicMachine;
        Target target = new Target(id, name, dim, x, y, z, machineTarget, identity);
        if (machine instanceof MTEMultiBlockBase) {
            return MultiBlockReader.read(tile, target, block, identity, (MTEMultiBlockBase) machine, scope);
        }
        if (machine instanceof MTEBasicMachine) {
            return SingleMachineReader.read(tile, target, block, identity, (MTEBasicMachine) machine);
        }
        return container(tile, target, block, identity);
    }

    /** 取 GT 元实体。 */
    private static IMetaTileEntity machineOf(TileEntity tile) {
        if (tile instanceof IGregTechTileEntity) {
            return ((IGregTechTileEntity) tile).getMetaTileEntity();
        }
        return null;
    }

    /** 普通容器：知道格数与内容，不知道角色。 */
    private static BlockSnapshot container(TileEntity tile, Target target, BlockInfo block, BlockIdentity identity) {
        Map<String, Content> contents = new LinkedHashMap<>();
        List<SlotGroup> groups = new ArrayList<>();
        Integer total = null;
        Integer limit = null;
        if (tile instanceof IInventory) {
            IInventory inventory = (IInventory) tile;
            total = inventory.getSizeInventory();
            limit = SlotReader.limitOf(inventory);
            SlotReader.readItems(tile, inventory, 0, total, contents);
        }
        List<FluidTankInfo> tanks = SlotReader.tanksOf(tile);
        if (!tanks.isEmpty()) {
            SlotGroup group = SlotReader.fluidGroup("fluidIn", 0, tanks.size(), tanks);
            if (group != null) {
                groups.add(group);
            }
            SlotReader.readFluids(tanks, 0, tanks.size(), contents);
        }
        Coverage coverage = tile instanceof IInventory || !tanks.isEmpty() ? Coverage.INVENTORY : Coverage.UNKNOWN;
        return new BlockSnapshot(
            target,
            block,
            coverage,
            identity.tier(),
            null,
            null,
            null,
            List.of(),
            new Slots(groups, total, limit),
            contents,
            null,
            null,
            null,
            List.of(),
            summarize(contents),
            HatchCoverage.NONE);
    }

    /** 统计容器里的种类与总数。 */
    private static Summary summarize(Map<String, Content> contents) {
        int kinds = 0;
        int total = 0;
        for (Content content : contents.values()) {
            if (content.count() != null) {
                kinds++;
                total += content.count();
            }
        }
        return new Summary(kinds, total);
    }
}

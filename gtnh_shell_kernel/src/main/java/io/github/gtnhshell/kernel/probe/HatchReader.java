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
import gregtech.api.metatileentity.implementations.MTEHatchDynamo;
import gregtech.api.metatileentity.implementations.MTEHatchEnergy;
import gregtech.api.metatileentity.implementations.MTEHatchInput;
import gregtech.api.metatileentity.implementations.MTEHatchInputBus;
import gregtech.api.metatileentity.implementations.MTEHatchMaintenance;
import gregtech.api.metatileentity.implementations.MTEHatchMuffler;
import gregtech.api.metatileentity.implementations.MTEHatchOutput;
import gregtech.api.metatileentity.implementations.MTEHatchOutputBus;
import gregtech.api.metatileentity.implementations.MTETieredMachineBlock;
import gregtech.common.tileentities.machines.MTEHatchInputBusME;
import io.github.gtnhshell.kernel.identity.IdentityReader;
import io.github.gtnhshell.kernel.identity.Tiers;
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.Content;
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.Hatch;
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.SlotGroup;
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.Slots;

/** 把一个仓读成快照：种类、名字、坐标、槽位与内容、配置。 */
public final class HatchReader {

    private HatchReader() {}

    /**
     * 读一个仓。
     *
     * @param hatch 仓的元实体
     * @return 仓快照
     */
    public static Hatch read(IMetaTileEntity hatch) {
        TileEntity tile = tileOf(hatch);
        String kind = kindOf(hatch);
        String name = IdentityReader.of(tile)
            .displayName();
        Map<String, Content> contents = new LinkedHashMap<>();
        List<SlotGroup> groups = new ArrayList<>();

        if (hatch instanceof IInventory) {
            IInventory inventory = (IInventory) hatch;
            int size = inventory.getSizeInventory();
            Integer limit = SlotReader.limitOf(inventory);
            String role = isOutput(hatch) ? "output" : "input";
            SlotGroup group = SlotReader.itemGroup(role, 0, size, limit);
            if (group != null) {
                groups.add(group);
            }
            SlotReader.readItems(tile, inventory, 0, size, contents);
        }

        List<FluidTankInfo> tanks = SlotReader.tanksOf(tile);
        if (!tanks.isEmpty()) {
            String role = hatch instanceof MTEHatchOutput ? "fluidOut" : "fluidIn";
            SlotGroup group = SlotReader.fluidGroup(role, 0, tanks.size(), tanks);
            if (group != null) {
                groups.add(group);
            }
            SlotReader.readFluids(tanks, 0, tanks.size(), contents);
        }

        String voltage = hatch instanceof MTETieredMachineBlock ? Tiers.of(((MTETieredMachineBlock) hatch).mTier)
            : null;
        List<String> missing = missingTools(hatch);
        Boolean autoPull = hatch instanceof MTEHatchInputBusME ? Reflect.boolField(hatch, "autoPullItemList") : null;
        int x = tile == null ? 0 : tile.xCoord;
        int y = tile == null ? 0 : tile.yCoord;
        int z = tile == null ? 0 : tile.zCoord;
        return new Hatch(
            io.github.gtnhshell.kernel.identity.HatchIds.of(x, y, z),
            x,
            y,
            z,
            kind,
            name,
            new Slots(groups, null, null),
            contents,
            voltage,
            missing,
            autoPull);
    }

    /**
     * 仓的种类。
     *
     * @param hatch 仓
     * @return 种类名
     */
    public static String kindOf(IMetaTileEntity hatch) {
        if (hatch instanceof MTEHatchInputBus) {
            return "input_bus";
        }
        if (hatch instanceof MTEHatchOutputBus) {
            return "output_bus";
        }
        if (hatch instanceof MTEHatchInput) {
            return "input_hatch";
        }
        if (hatch instanceof MTEHatchOutput) {
            return "output_hatch";
        }
        if (hatch instanceof MTEHatchDynamo) {
            return "dynamo";
        }
        if (hatch instanceof MTEHatchEnergy) {
            return "energy";
        }
        if (hatch instanceof MTEHatchMaintenance) {
            return "maintenance";
        }
        if (hatch instanceof MTEHatchMuffler) {
            return "muffler";
        }
        return "unknown";
    }

    /** 输出类仓。 */
    private static boolean isOutput(IMetaTileEntity hatch) {
        return hatch instanceof MTEHatchOutputBus || hatch instanceof MTEHatchOutput;
    }

    /** 仓所在的方块实体。 */
    private static TileEntity tileOf(IMetaTileEntity hatch) {
        IGregTechTileEntity base = hatch.getBaseMetaTileEntity();
        return base instanceof TileEntity ? (TileEntity) base : null;
    }

    /**
     * 维修仓缺哪些工具。
     *
     * @param hatch 仓
     * @return 缺的工具 id 列表；不是维修仓时为空
     */
    static List<String> missingTools(IMetaTileEntity hatch) {
        List<String> missing = new ArrayList<>();
        if (hatch instanceof MTEHatchMaintenance) {
            addMissing(missing, hatch, "mWrench", "wrench");
            addMissing(missing, hatch, "mScrewdriver", "screwdriver");
            addMissing(missing, hatch, "mSoftMallet", "soft_mallet");
            addMissing(missing, hatch, "mHardHammer", "hard_hammer");
            addMissing(missing, hatch, "mSolderingTool", "soldering_tool");
            addMissing(missing, hatch, "mCrowbar", "crowbar");
        }
        return missing;
    }

    /** 缺了就记一笔。 */
    private static void addMissing(List<String> missing, Object target, String field, String label) {
        Boolean present = Reflect.boolField(target, field);
        if (Boolean.FALSE.equals(present)) {
            missing.add(label);
        }
    }
}

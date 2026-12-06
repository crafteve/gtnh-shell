package io.github.gtnhshell.kernel.probe;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import net.minecraft.inventory.IInventory;
import net.minecraft.tileentity.TileEntity;

import gregtech.api.interfaces.metatileentity.IMetaTileEntity;
import gregtech.api.interfaces.tileentity.IGregTechTileEntity;
import gregtech.api.metatileentity.implementations.MTEMultiBlockBase;
import gregtech.api.util.GTRecipe;
import io.github.gtnhshell.kernel.identity.BlockIdentity;
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot;
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.BlockInfo;
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.Config;
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.Content;
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.Hatch;
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.Slots;
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.State;
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.Target;
import io.github.gtnhshell.kernel.probe.snapshot.Coverage;

/**
 * GT 多方块控制器：成型、维修、每个仓、运行状态。
 *
 * <p>
 * 多方块自己不放料，料在仓里，所以槽位与内容都下沉到 {@code hatches} 里，控制器本身只报状态与配置。
 */
public final class MultiBlockReader {

    /** 成型错误最多列几条，防止异常结构把报告撑爆。 */
    private static final int MAX_STRUCTURE_ERRORS = 8;

    private MultiBlockReader() {}

    /**
     * 读一台多方块控制器。
     *
     * @param tile     方块实体
     * @param target   探测目标
     * @param block    方块信息
     * @param identity 身份
     * @param machine  GT 元实体
     * @return 快照
     */
    public static BlockSnapshot read(TileEntity tile, Target target, BlockInfo block, BlockIdentity identity,
        MTEMultiBlockBase machine) {
        List<Hatch> hatches = new ArrayList<>();
        addAll(hatches, machine.mInputBusses);
        addAll(hatches, machine.mOutputBusses);
        addAll(hatches, machine.mInputHatches);
        addAll(hatches, machine.mOutputHatches);
        addAll(hatches, machine.mEnergyHatches);
        addAll(hatches, machine.mDynamoHatches);
        addAll(hatches, machine.mMaintenanceHatches);
        addAll(hatches, machine.mMufflerHatches);

        Boolean formed = asBoolean(Reflect.call(machine, "isStructureValid"));
        List<String> structureErrors = structureErrorsOf(machine);
        State state = stateOf(tile, machine);
        Config config = configOf(tile, machine);
        return new BlockSnapshot(
            target,
            block,
            Coverage.GT_MULTIBLOCK,
            identity.tier(),
            null,
            ownerOf(tile),
            formed,
            structureErrors,
            new Slots(List.of(), null, null),
            Map.of(),
            null,
            config,
            state,
            hatches,
            null);
    }

    /** 批量读仓。 */
    private static void addAll(List<Hatch> hatches, List<? extends IMetaTileEntity> list) {
        if (list == null) {
            return;
        }
        for (IMetaTileEntity hatch : list) {
            if (hatch != null) {
                hatches.add(HatchReader.read(hatch));
            }
        }
    }

    /** 成型错误的文本列表。 */
    private static List<String> structureErrorsOf(MTEMultiBlockBase machine) {
        Object value = Reflect.field(machine, "structureErrors");
        List<String> errors = new ArrayList<>();
        if (value instanceof Iterable<?>iterable) {
            for (Object item : iterable) {
                if (errors.size() >= MAX_STRUCTURE_ERRORS) {
                    break;
                }
                if (item != null) {
                    errors.add(String.valueOf(item));
                }
            }
        }
        return errors;
    }

    /** 主人名。 */
    private static String ownerOf(TileEntity tile) {
        if (tile instanceof IGregTechTileEntity) {
            try {
                String owner = ((IGregTechTileEntity) tile).getOwnerName();
                return owner == null || owner.isEmpty() ? null : owner;
            } catch (RuntimeException e) {
                return null;
            }
        }
        return null;
    }

    /** 布尔转换。 */
    private static Boolean asBoolean(Object value) {
        return value instanceof Boolean ? (Boolean) value : null;
    }

    /** 运行状态。 */
    private static State stateOf(TileEntity tile, MTEMultiBlockBase machine) {
        Integer now = Reflect.intField(machine, "mProgresstime");
        Integer total = Reflect.intField(machine, "mMaxProgresstime");
        String check = SingleMachineReader.checkOf(machine);
        String shutdown = SingleMachineReader.shutdownOf(tile, machine);
        List<Content> in = new ArrayList<>();
        List<Content> out = new ArrayList<>();
        GTRecipe recipe = recipeOf(machine);
        Integer parallel = null;
        if (recipe != null) {
            SingleMachineReader.addStacks(recipe.mInputs, in);
            SingleMachineReader.addFluids(recipe.mFluidInputs, in);
            SingleMachineReader.addStacks(recipe.mOutputs, out);
            SingleMachineReader.addFluids(recipe.mFluidOutputs, out);
        }
        Integer lastParallel = Reflect.intField(machine, "lastParallel");
        if (lastParallel != null) {
            parallel = lastParallel;
        }
        Integer efficiency = Reflect.intField(machine, "mEfficiency");
        Integer pollution = Reflect.intField(machine, "mPollution");
        List<String> maintenance = new ArrayList<>();
        if (machine.mMaintenanceHatches != null) {
            for (IMetaTileEntity hatch : machine.mMaintenanceHatches) {
                maintenance.addAll(HatchReader.missingTools(hatch));
            }
        }
        String phase = SingleMachineReader.phaseOf(check, now == null ? 0 : now, total == null ? 0 : total);
        return new State(
            phase,
            now == null ? 0 : now,
            total == null ? 0 : total,
            in,
            out,
            parallel,
            check,
            shutdown,
            efficiency == null ? null : efficiency / 100,
            pollution,
            maintenance);
    }

    /** 当前配方：多方块走 ProcessingLogic。 */
    private static GTRecipe recipeOf(MTEMultiBlockBase machine) {
        Object logic = Reflect.field(machine, "processingLogic");
        Object recipe = Reflect.field(logic, "lastRecipe");
        return recipe instanceof GTRecipe ? (GTRecipe) recipe : null;
    }

    /** 配置。 */
    private static Config configOf(TileEntity tile, MTEMultiBlockBase machine) {
        Integer circuit = null;
        Object slotValue = Reflect.call(machine, "getCircuitSlot");
        if (tile instanceof IInventory && slotValue instanceof Number) {
            IInventory inventory = (IInventory) tile;
            int slot = ((Number) slotValue).intValue();
            if (slot >= 0 && slot < inventory.getSizeInventory()) {
                circuit = circuitAt(inventory, slot);
            }
        }
        Integer mode = Reflect.intField(machine, "machineMode");
        Object voiding = Reflect.field(machine, "voidingMode");
        String voidingName = voiding == null ? null
            : voiding.toString()
                .toLowerCase(Locale.ROOT);
        return new Config(
            circuit,
            mode == null ? null : String.valueOf(mode),
            Reflect.boolField(machine, "batchMode"),
            voidingName,
            Reflect.boolField(machine, "inputSeparation"),
            Reflect.boolField(machine, "mLockedToSingleRecipe"));
    }

    /** 电路槽里的配置值。 */
    private static Integer circuitAt(IInventory inventory, int slot) {
        try {
            net.minecraft.item.ItemStack stack = inventory.getStackInSlot(slot);
            if (stack == null || stack.getTagCompound() == null) {
                return null;
            }
            net.minecraft.nbt.NBTTagCompound tag = stack.getTagCompound();
            return tag.hasKey("configuration") ? tag.getInteger("configuration") : null;
        } catch (RuntimeException e) {
            return null;
        }
    }
}

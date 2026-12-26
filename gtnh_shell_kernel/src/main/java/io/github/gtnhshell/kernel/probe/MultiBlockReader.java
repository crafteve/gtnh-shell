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
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.HatchCoverage;
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.HatchSharing;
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
     * @param sharing  已核对的共用仓范围
     * @return 快照
     */
    public static BlockSnapshot read(TileEntity tile, Target target, BlockInfo block, BlockIdentity identity,
        MTEMultiBlockBase machine, HatchSharing sharing) {
        HatchSharing scope = sharing == null ? HatchSharing.NONE : sharing;
        List<Hatch> hatches = new ArrayList<>();
        for (HatchOrder.Group group : HatchOrder.groups(machine)) {
            addAll(hatches, group.hatches(), scope);
        }

        Boolean formed = Reflect.boolField(machine, "mMachine");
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
            null,
            HatchCoverage.of(hatches, scope.checkedBindings(), scope.incompleteIds()));
    }

    /** 批量读仓。 */
    private static void addAll(List<Hatch> hatches, List<? extends IMetaTileEntity> list, HatchSharing sharing) {
        if (list == null) {
            return;
        }
        for (IMetaTileEntity hatch : list) {
            if (hatch != null) {
                hatches.add(HatchReader.read(hatch, sharing));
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
        // 维护状态读控制器自己的六个开关。维修仓上的同名开关只表示「这个仓用工具修过」，
        // 机器没毛病时它照样是 false，按仓读会把正常机器报成六个工具全缺。
        List<String> maintenance = new ArrayList<>();
        if (machine.shouldCheckMaintenance()) {
            addMissing(maintenance, machine.mWrench, "wrench");
            addMissing(maintenance, machine.mScrewdriver, "screwdriver");
            addMissing(maintenance, machine.mSoftMallet, "soft_mallet");
            addMissing(maintenance, machine.mHardHammer, "hard_hammer");
            addMissing(maintenance, machine.mSolderingTool, "soldering_tool");
            addMissing(maintenance, machine.mCrowbar, "crowbar");
        }
        String phase = MachinePhase.of(check, now == null ? 0 : now, total == null ? 0 : total);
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
            circuit = CircuitValue.readSlot((IInventory) tile, ((Number) slotValue).intValue());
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

    /**
     * 缺了就记一笔。
     *
     * @param missing 缺的工具列表
     * @param fixed   这项修好了没有
     * @param tool    工具 id
     */
    private static void addMissing(List<String> missing, boolean fixed, String tool) {
        if (!fixed) {
            missing.add(tool);
        }
    }
}

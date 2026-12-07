package io.github.gtnhshell.kernel.probe;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.fluids.FluidTankInfo;

import gregtech.api.interfaces.tileentity.IGregTechTileEntity;
import gregtech.api.metatileentity.implementations.MTEBasicMachine;
import gregtech.api.util.GTRecipe;
import io.github.gtnhshell.kernel.identity.BlockIdentity;
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot;
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.BlockInfo;
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.Config;
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.Content;
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.Energy;
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.SlotGroup;
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.Slots;
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.State;
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.Target;
import io.github.gtnhshell.kernel.probe.snapshot.Coverage;

/** GT 单方块机器：槽位角色、配方、进度、能量、电路配置。 */
public final class SingleMachineReader {

    private SingleMachineReader() {}

    /**
     * 读一台单方块机器。
     *
     * @param tile     方块实体
     * @param target   探测目标
     * @param block    方块信息
     * @param identity 身份
     * @param machine  GT 元实体
     * @return 快照
     */
    public static BlockSnapshot read(TileEntity tile, Target target, BlockInfo block, BlockIdentity identity,
        MTEBasicMachine machine) {
        IInventory inventory = tile instanceof IInventory ? (IInventory) tile : null;
        Integer limit = SlotReader.limitOf(inventory);
        int inputStart = machine.getInputSlot();
        int inputCount = machine.mInputSlotCount;
        int outputStart = machine.getOutputSlot();
        int outputCount = machine.mOutputItems.length;

        List<SlotGroup> groups = new ArrayList<>();
        add(groups, SlotReader.itemGroup("input", inputStart, inputCount, limit));
        add(groups, SlotReader.itemGroup("output", outputStart, outputCount, limit));

        Map<String, Content> contents = new LinkedHashMap<>();
        SlotReader.readItems(inventory, inputStart, inputCount, contents);
        SlotReader.readItems(inventory, outputStart, outputCount, contents);

        List<FluidTankInfo> tanks = SlotReader.tanksOf(tile);
        if (!tanks.isEmpty()) {
            addFluidGroups(groups, machine, tanks);
            SlotReader.readFluids(tanks, 0, tanks.size(), contents);
        }

        Energy energy = energyOf(tile, machine);
        Config config = new Config(circuitOf(inventory, machine.getCircuitSlot()), null, null, null, null, null);
        State state = stateOf(tile, machine);
        return new BlockSnapshot(
            target,
            block,
            Coverage.GT_SINGLE,
            identity.tier(),
            facingOf(machine),
            ownerOf(tile),
            null,
            List.of(),
            new Slots(groups, null, null),
            contents,
            energy,
            config,
            state,
            List.of(),
            null);
    }

    /**
     * 按机器自己的开关区分进料罐与产物罐。
     *
     * <p>
     * GT 的单方块机器用 hasInputFluidSlot / hasOutputFluidSlot 两个布尔决定它有几个罐、每个罐是干嘛的。
     * 不能按「罐的数量」猜：流体提取机只有一个罐，但那是产物罐，猜成进料罐会误导调用方。
     * 两个开关都读不到时才退回按数量猜。
     */
    private static void addFluidGroups(List<SlotGroup> groups, MTEBasicMachine machine, List<FluidTankInfo> tanks) {
        Boolean hasInput = Reflect.boolField(machine, "hasInputFluidSlot");
        Boolean hasOutput = Reflect.boolField(machine, "hasOutputFluidSlot");
        if (Boolean.TRUE.equals(hasInput) && Boolean.TRUE.equals(hasOutput)) {
            add(groups, SlotReader.fluidGroup("fluidIn", 0, 1, tanks));
            add(groups, SlotReader.fluidGroup("fluidOut", 1, tanks.size(), tanks));
            return;
        }
        if (Boolean.TRUE.equals(hasOutput) && !Boolean.TRUE.equals(hasInput)) {
            add(groups, SlotReader.fluidGroup("fluidOut", 0, tanks.size(), tanks));
            return;
        }
        if (Boolean.TRUE.equals(hasInput) && !Boolean.TRUE.equals(hasOutput)) {
            add(groups, SlotReader.fluidGroup("fluidIn", 0, tanks.size(), tanks));
            return;
        }
        if (tanks.size() >= 2) {
            add(groups, SlotReader.fluidGroup("fluidIn", 0, 1, tanks));
            add(groups, SlotReader.fluidGroup("fluidOut", 1, tanks.size(), tanks));
        } else {
            add(groups, SlotReader.fluidGroup("fluidIn", 0, tanks.size(), tanks));
        }
    }

    /** 只把非空分组加进去。 */
    private static void add(List<SlotGroup> groups, SlotGroup group) {
        if (group != null) {
            groups.add(group);
        }
    }

    /** 朝向。 */
    private static String facingOf(MTEBasicMachine machine) {
        return machine.mMainFacing == null ? null
            : machine.mMainFacing.name()
                .toLowerCase(java.util.Locale.ROOT);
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

    /** 能量：储能、上限、当前每 tick 消耗、电流。 */
    private static Energy energyOf(TileEntity tile, MTEBasicMachine machine) {
        Integer stored = null;
        Integer capacity = null;
        if (tile instanceof IGregTechTileEntity) {
            IGregTechTileEntity base = (IGregTechTileEntity) tile;
            Long storedValue = asLong(Reflect.call(base, "getStoredEU"));
            Long capacityValue = asLong(Reflect.call(base, "getEUCapacity"));
            stored = storedValue == null ? null : (int) Math.min(Integer.MAX_VALUE, storedValue);
            capacity = capacityValue == null ? null : (int) Math.min(Integer.MAX_VALUE, capacityValue);
        }
        Integer eut = Reflect.intField(machine, "mEUt");
        Integer amperage = Reflect.intField(machine, "mAmperage");
        if (stored == null && capacity == null && eut == null && amperage == null) {
            return null;
        }
        // GT 用负数表示耗电，对外统一成「正数消耗、负数产出」。
        Integer normalizedEut = eut == null ? null : -eut;
        return new Energy(stored, capacity, normalizedEut, amperage);
    }

    /** 长整数转换。 */
    private static Long asLong(Object value) {
        return value instanceof Number ? ((Number) value).longValue() : null;
    }

    /** 电路配置：读电路槽里物品的 NBT。 */
    private static Integer circuitOf(IInventory inventory, int slot) {
        if (inventory == null || slot < 0 || slot >= inventory.getSizeInventory()) {
            return null;
        }
        try {
            ItemStack stack = inventory.getStackInSlot(slot);
            if (stack == null || stack.getTagCompound() == null) {
                return null;
            }
            NBTTagCompound tag = stack.getTagCompound();
            return tag.hasKey("configuration") ? tag.getInteger("configuration") : null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** 运行状态。 */
    private static State stateOf(TileEntity tile, MTEBasicMachine machine) {
        int now = machine.mProgresstime;
        int total = machine.mMaxProgresstime;
        String check = checkOf(machine);
        String shutdown = shutdownOf(tile, machine);
        List<Content> in = new ArrayList<>();
        List<Content> out = new ArrayList<>();
        Integer parallel = null;
        GTRecipe recipe = recipeOf(machine);
        if (recipe != null) {
            addStacks(recipe.mInputs, in);
            addFluids(recipe.mFluidInputs, in);
            addStacks(recipe.mOutputs, out);
            addFluids(recipe.mFluidOutputs, out);
            parallel = 1;
        }
        String phase = phaseOf(check, now, total);
        return new State(phase, now, total, in, out, parallel, check, shutdown, null, null, List.of());
    }

    /** 主状态判定：有进度就是跑，缺电/输出满算卡住，其余算闲着。 */
    static String phaseOf(String check, int now, int total) {
        if ("success".equals(check)) {
            return "running";
        }
        if (now > 0 && total > 0) {
            return "running";
        }
        if (check != null) {
            if (check.endsWith("_output_full") || check.startsWith("insufficient_")) {
                return "blocked";
            }
        }
        return "idle";
    }

    /** 配方检查结果：普通实现只给 simple_result，真正的原因在它的翻译键尾巴里。 */
    static String checkOf(Object machine) {
        Object result = Reflect.field(machine, "checkRecipeResult");
        Object id = Reflect.call(result, "getID");
        if ("simple_result".equals(id)) {
            Object key = Reflect.call(result, "getTranslationKey");
            if (key instanceof String) {
                String prefix = "GT5U.gui.text.recipe_result.";
                return ((String) key).startsWith(prefix) ? ((String) key).substring(prefix.length()) : (String) key;
            }
        }
        return id instanceof String ? (String) id : null;
    }

    /** 停机原因。 */
    static String shutdownOf(TileEntity tile, Object machine) {
        Object reason = Reflect.field(machine, "mShutDownReason");
        if (reason == null && tile instanceof IGregTechTileEntity) {
            reason = Reflect.field(tile, "mShutDownReason");
        }
        Object id = Reflect.call(reason, "getID");
        return id instanceof String ? (String) id : null;
    }

    /** 当前配方。 */
    static GTRecipe recipeOf(Object machine) {
        Object recipe = Reflect.field(machine, "mLastRecipe");
        return recipe instanceof GTRecipe ? (GTRecipe) recipe : null;
    }

    /** 把物品栈数组加进内容列表。 */
    static void addStacks(ItemStack[] stacks, List<Content> out) {
        if (stacks == null) {
            return;
        }
        for (ItemStack stack : stacks) {
            Content content = Stacks.item(stack);
            if (content != null) {
                out.add(content);
            }
        }
    }

    /** 把流体栈数组加进内容列表。 */
    static void addFluids(net.minecraftforge.fluids.FluidStack[] stacks, List<Content> out) {
        if (stacks == null) {
            return;
        }
        for (net.minecraftforge.fluids.FluidStack stack : stacks) {
            Content content = Stacks.fluid(stack);
            if (content != null) {
                out.add(content);
            }
        }
    }
}

package io.github.gtnhshell.kernel.transfer;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;

import gregtech.api.interfaces.IConfigurationCircuitSupport;
import gregtech.api.interfaces.metatileentity.IMetaTileEntity;
import gregtech.api.interfaces.tileentity.IGregTechTileEntity;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.implementations.MTEBasicMachine;
import gregtech.api.metatileentity.implementations.MTEHatchInput;
import gregtech.api.metatileentity.implementations.MTEHatchInputBus;
import gregtech.api.metatileentity.implementations.MTEHatchInputBusCompressed;
import gregtech.api.metatileentity.implementations.MTEHatchOutput;
import gregtech.api.metatileentity.implementations.MTEHatchOutputBus;
import gregtech.api.metatileentity.implementations.MTEHatchOutputBusCompressed;
import gregtech.api.metatileentity.implementations.MTEMultiBlockBase;
import gregtech.common.tileentities.machines.MTEHatchCraftingInputME;
import gregtech.common.tileentities.machines.MTEHatchInputBusME;
import gregtech.common.tileentities.machines.MTEHatchInputME;
import io.github.gtnhshell.kernel.identity.HatchColors;
import io.github.gtnhshell.kernel.identity.HatchIds;
import io.github.gtnhshell.kernel.probe.DrawerReader;
import io.github.gtnhshell.kernel.probe.HatchOrder;
import io.github.gtnhshell.kernel.probe.Stacks;
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.Content;

/**
 * 一台方块的可读位置清单：单方块的输入输出槽、多方块的各个仓、普通容器的全部槽。
 *
 * <p>
 * 搬运与清场共用这一份枚举：槽位角色、电路槽跳过、特殊仓跳过、自动补充仓标记都只在这里判，
 * 不在调用方各写一遍。这里是纯读取，不写世界。
 */
public final class MachineSlots {

    /** 单槽堆叠上限的安全值。 */
    private static final int STACK_LIMIT = 64;

    private MachineSlots() {}

    /**
     * 一个多方块仓。
     *
     * @param id          稳定 id，由坐标派生
     * @param hatch       仓
     * @param inputBus    是否输入总线
     * @param outputBus   是否输出总线
     * @param inputHatch  是否输入仓
     * @param outputHatch 是否输出仓
     * @param uncleanable 是否会自动补充内容
     */
    public record HatchRef(String id, MetaTileEntity hatch, boolean inputBus, boolean outputBus, boolean inputHatch,
        boolean outputHatch, boolean uncleanable) {}

    /**
     * 一个物品位置。
     *
     * @param key         位置键：单方块与普通容器是槽号，多方块是仓 id 加冒号加槽号
     * @param input       是否可当输入读
     * @param output      是否可当输出读
     * @param uncleanable 是否属于会自动补充的仓
     * @param content     当前内容，空槽为 null
     * @param limit       单槽堆叠上限
     * @param color       所属仓的规范颜色名；不是多方块仓时为 null
     */
    public record ItemSlot(String key, boolean input, boolean output, boolean uncleanable, Content content, int limit,
        String color) {}

    /**
     * 一个流体位置。
     *
     * @param key         位置键：整端为 fluid，多方块为仓 id
     * @param input       是否可当输入读
     * @param output      是否可当输出读
     * @param uncleanable 是否属于会自动补充的仓
     * @param contents    位置里的流体内容，空罐不出现
     * @param color       所属仓的规范颜色名；不是多方块仓时为 null
     */
    public record FluidSlot(String key, boolean input, boolean output, boolean uncleanable, List<Content> contents,
        String color) {}

    /**
     * 摊平一个多方块的全部仓。
     *
     * <p>
     * 顺序由 {@link HatchOrder} 决定，跳过 ME 与压缩仓：它们的库存是虚拟视图，不能按普通仓读写。
     *
     * @param multi 控制器
     * @return 仓列表
     */
    public static List<HatchRef> hatches(MTEMultiBlockBase multi) {
        return collect(multi, false);
    }

    /**
     * 摊平一个多方块的全部仓，包含 ME 与压缩仓。
     *
     * <p>
     * 配电路要用这一份：ME 输入总线与压缩总线虽然库存是虚拟视图，但它们的虚拟电路板槽是真的，
     * 不能跟搬运共用「跳过特殊仓」的过滤。
     *
     * @param multi 控制器
     * @return 全部仓，顺序与 {@link HatchOrder} 一致
     */
    public static List<HatchRef> allHatches(MTEMultiBlockBase multi) {
        return collect(multi, true);
    }

    /**
     * 有虚拟电路板槽的仓：只认 {@code IConfigurationCircuitSupport}。
     *
     * @param multi 控制器
     * @return 有电路槽的仓
     */
    public static List<HatchRef> circuitHatches(MTEMultiBlockBase multi) {
        List<HatchRef> result = new ArrayList<>();
        for (HatchRef ref : allHatches(multi)) {
            if (ref.hatch() instanceof IConfigurationCircuitSupport) {
                result.add(ref);
            }
        }
        return result;
    }

    /** 按是否包含特殊仓摊平。 */
    private static List<HatchRef> collect(MTEMultiBlockBase multi, boolean includeSpecial) {
        List<HatchRef> hatches = new ArrayList<>();
        for (HatchOrder.Group group : HatchOrder.groups(multi)) {
            addAll(hatches, group.hatches(), group.input(), group.output(), includeSpecial);
        }
        return hatches;
    }

    /**
     * 列出一个方块的全部物品位置。
     *
     * @param tile 方块实体
     * @return 位置列表；不是容器时为空
     */
    public static List<ItemSlot> items(TileEntity tile) {
        return items(tile, false);
    }

    /**
     * 列出一个方块的全部物品位置。
     *
     * @param tile            方块实体
     * @param skipUncleanable 是否跳过会自动补充内容的仓
     * @return 位置列表；不是容器时为空
     */
    public static List<ItemSlot> items(TileEntity tile, boolean skipUncleanable) {
        List<ItemSlot> slots = new ArrayList<>();
        IMetaTileEntity machine = metaOf(tile);
        if (machine instanceof MTEMultiBlockBase multi) {
            for (HatchRef ref : hatches(multi)) {
                if (skipUncleanable && ref.uncleanable()) {
                    continue;
                }
                IInventory inventory = inventoryOf(ref.hatch());
                if (inventory == null) {
                    continue;
                }
                int circuit = ref.hatch() instanceof MTEHatchInputBus bus ? bus.getCircuitSlot() : -1;
                addItemRange(slots, ref, inventory, circuit);
            }
            return slots;
        }
        if (machine instanceof MTEBasicMachine single && tile instanceof IInventory inventory) {
            int circuit = single.getCircuitSlot();
            addItemRange(slots, null, inventory, circuit, single.getInputSlot(), single.mInputSlotCount, true, false);
            addItemRange(
                slots,
                null,
                inventory,
                circuit,
                single.getOutputSlot(),
                single.mOutputItems.length,
                false,
                true);
            return slots;
        }
        if (tile instanceof IInventory inventory) {
            // 抽屉这类容器按物品栈报数会截到 64，真实数量问它自己的抽屉接口。
            long[] counts = DrawerReader.counts(tile, inventory.getSizeInventory());
            for (int slot = 0; slot < inventory.getSizeInventory(); slot++) {
                slots.add(
                    new ItemSlot(
                        String.valueOf(slot),
                        true,
                        true,
                        false,
                        DrawerReader.truth(counts, slot, contentOf(inventory, slot)),
                        limitOf(inventory),
                        null));
            }
        }
        return slots;
    }

    /**
     * 列出一个方块的全部流体位置。
     *
     * @param tile 方块实体
     * @return 位置列表；不是流体容器时为空
     */
    public static List<FluidSlot> fluids(TileEntity tile) {
        return fluids(tile, false);
    }

    /**
     * 列出一个方块的全部流体位置。
     *
     * @param tile            方块实体
     * @param skipUncleanable 是否跳过会自动补充内容的仓
     * @return 位置列表；不是流体容器时为空
     */
    public static List<FluidSlot> fluids(TileEntity tile, boolean skipUncleanable) {
        List<FluidSlot> slots = new ArrayList<>();
        IMetaTileEntity machine = metaOf(tile);
        if (machine instanceof MTEMultiBlockBase multi) {
            for (HatchRef ref : hatches(multi)) {
                if (!ref.inputHatch() && !ref.outputHatch()) {
                    continue;
                }
                if (skipUncleanable && ref.uncleanable()) {
                    continue;
                }
                slots.add(
                    new FluidSlot(
                        ref.id(),
                        ref.inputHatch(),
                        ref.outputHatch(),
                        ref.uncleanable(),
                        tankContents(ref.hatch()),
                        colorOf(ref)));
            }
            return slots;
        }
        if (tile instanceof net.minecraftforge.fluids.IFluidHandler) {
            slots.add(new FluidSlot("fluid", true, true, false, tankContents(tile), null));
        }
        return slots;
    }

    /** 一个仓或整端的罐内容。 */
    private static List<Content> tankContents(MetaTileEntity hatch) {
        Object hatchTile = hatch.getBaseMetaTileEntity();
        return hatchTile instanceof TileEntity tile ? tankContents(tile) : List.of();
    }

    /** 一个方块实体的罐内容。 */
    private static List<Content> tankContents(TileEntity tile) {
        List<Content> contents = new ArrayList<>();
        for (net.minecraftforge.fluids.FluidTankInfo tank : io.github.gtnhshell.kernel.probe.SlotReader.tanksOf(tile)) {
            if (tank.fluid == null) {
                continue;
            }
            Content content = Stacks.fluid(tank.fluid);
            if (content != null) {
                contents.add(content);
            }
        }
        return contents;
    }

    /** 批量加仓；输入输出分类由列表本身决定。 */
    private static void addAll(List<HatchRef> out, List<? extends MetaTileEntity> list, boolean input, boolean output,
        boolean includeSpecial) {
        if (list == null) {
            return;
        }
        for (MetaTileEntity hatch : list) {
            if (hatch == null || (!includeSpecial && isSpecial(hatch))) {
                continue;
            }
            boolean inputBus = input && hatch instanceof MTEHatchInputBus;
            boolean outputBus = output && hatch instanceof MTEHatchOutputBus;
            boolean inputHatch = input && hatch instanceof MTEHatchInput;
            boolean outputHatch = output && hatch instanceof MTEHatchOutput;
            out.add(
                new HatchRef(
                    idOf(hatch),
                    hatch,
                    inputBus,
                    outputBus,
                    inputHatch,
                    outputHatch,
                    UncleanableHatches.isUncleanable(hatch)));
        }
    }

    /** 单方块的一组槽。 */
    private static void addItemRange(List<ItemSlot> out, HatchRef ref, IInventory inventory, int circuitSlot, int start,
        int count, boolean input, boolean output) {
        for (int index = start; index < start + count; index++) {
            if (index < 0 || index >= inventory.getSizeInventory() || index == circuitSlot) {
                continue;
            }
            String key = ref == null ? String.valueOf(index) : ref.id() + ":" + index;
            out.add(
                new ItemSlot(
                    key,
                    input,
                    output,
                    ref != null && ref.uncleanable(),
                    contentOf(inventory, index),
                    limitOf(inventory),
                    colorOf(ref)));
        }
    }

    /** 多方块的一个仓的全部槽。 */
    private static void addItemRange(List<ItemSlot> out, HatchRef ref, IInventory inventory, int circuitSlot) {
        for (int index = 0; index < inventory.getSizeInventory(); index++) {
            if (index == circuitSlot) {
                continue;
            }
            out.add(
                new ItemSlot(
                    ref.id() + ":" + index,
                    ref.inputBus(),
                    ref.outputBus(),
                    ref.uncleanable(),
                    contentOf(inventory, index),
                    limitOf(inventory),
                    colorOf(ref)));
        }
    }

    /** 取元实体。 */
    private static IMetaTileEntity metaOf(TileEntity tile) {
        if (tile instanceof IGregTechTileEntity gregtech) {
            return gregtech.getMetaTileEntity();
        }
        return null;
    }

    /**
     * 方块的库存。
     *
     * <p>
     * 搬运、配电路与读电路共用这一份：多方块的仓是元实体、单方块是方块实体本身，
     * 两种宿主都从这里取，别再各写一遍。
     *
     * @param tile 方块实体
     * @return 库存；不是容器时为 null
     */
    public static IInventory inventoryOf(TileEntity tile) {
        return tile instanceof IInventory inventory ? inventory : null;
    }

    /**
     * 仓的库存。
     *
     * @param hatch 仓
     * @return 库存；不是容器或读失败时为 null
     */
    public static IInventory inventoryOf(MetaTileEntity hatch) {
        if (hatch == null) {
            return null;
        }
        try {
            Object hatchTile = hatch.getBaseMetaTileEntity();
            return hatchTile instanceof IInventory inventory ? inventory : null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** 安全读一个槽。 */
    private static Content contentOf(IInventory inventory, int slot) {
        try {
            ItemStack stack = inventory.getStackInSlot(slot);
            return Stacks.item(stack);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /**
     * 单槽上限，与搬运口径一致：取库存上限与 64 的较小值。
     *
     * @param inventory 容器
     * @return 上限
     */
    public static int limitOf(IInventory inventory) {
        try {
            return Math.min(STACK_LIMIT, inventory.getInventoryStackLimit());
        } catch (RuntimeException e) {
            return STACK_LIMIT;
        }
    }

    /** 仓的稳定 id，与探针同源：都由坐标派生。 */
    private static String idOf(MetaTileEntity hatch) {
        Object hatchTile = hatch.getBaseMetaTileEntity();
        if (hatchTile instanceof TileEntity tileEntity) {
            return HatchIds.of(tileEntity.xCoord, tileEntity.yCoord, tileEntity.zCoord);
        }
        return "unknown";
    }

    /** 仓的规范颜色名；单方块与普通容器不参与染色投料。 */
    private static String colorOf(HatchRef ref) {
        if (ref == null || ref.hatch() == null) {
            return null;
        }
        return HatchColors.name(HatchColors.read(ref.hatch()));
    }

    /**
     * 特殊仓：库存是虚拟视图，不能按普通仓读写。
     *
     * <p>
     * 只排除 ME 仓与压缩总线。四重输入仓虽然挂四个罐，但它是正经的输入仓，按仓读写完全成立。
     */
    private static boolean isSpecial(MetaTileEntity hatch) {
        return hatch instanceof MTEHatchInputBusME || hatch instanceof MTEHatchInputME
            || hatch instanceof MTEHatchCraftingInputME
            || hatch instanceof MTEHatchInputBusCompressed
            || hatch instanceof MTEHatchOutputBusCompressed;
    }
}

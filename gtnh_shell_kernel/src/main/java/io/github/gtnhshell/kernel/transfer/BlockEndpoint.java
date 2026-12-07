package io.github.gtnhshell.kernel.transfer;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTankInfo;
import net.minecraftforge.fluids.IFluidHandler;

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
import io.github.gtnhshell.kernel.console.NamedBinding;
import io.github.gtnhshell.kernel.console.TileConsole;
import io.github.gtnhshell.kernel.probe.Reflect;
import io.github.gtnhshell.kernel.probe.Stacks;
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.Content;

/**
 * 绑定方块的端点：箱子、储罐、GT 单方块机器、GT 多方块的各个仓。
 *
 * <p>
 * 写入不做面校验：不调 {@code allowPutStack} / {@code canInsertItem}，不看朝向、盖板与输入禁用，
 * 直接改库存数组。控制台是玩家的手，不是管道。
 *
 * <p>
 * 多方块的料在仓里，所以按控制器元实体上的仓列表逐个摊平；位置键带 {@code h&lt;序号&gt;:} 前缀，
 * 序号与探针遍历仓的顺序一致，和库存检索给出的键对得上。
 *
 * <p>
 * 流体端点的位置是**聚合**的：GT 的 {@code IFluidHandler} 只按液体种类灌装、不暴露罐下标，所以
 * 按罐给步骤没有意义，整端就是一个位置。
 */
public final class BlockEndpoint implements IEndpoint {

    /** 多方块仓前缀的结束符。 */
    private static final char HATCH_SEPARATOR = ':';

    /** 控制台，用来取世界。 */
    private final TileConsole console;

    /** 绑定记录。 */
    private final NamedBinding binding;

    /** 方块实体，懒解析。 */
    private TileEntity tile;

    /** 解析过没有。 */
    private boolean resolved;

    /** 读不到的原因。 */
    private String failureCode;

    /**
     * 构造。
     *
     * @param console 控制台
     * @param binding 绑定记录
     */
    public BlockEndpoint(TileConsole console, NamedBinding binding) {
        this.console = console;
        this.binding = binding;
    }

    @Override
    public String id() {
        return binding.id();
    }

    @Override
    public String name() {
        return binding.name();
    }

    @Override
    public EndpointView view(MoveRequest request, boolean asTarget) {
        resolve();
        if (tile == null) {
            return EndpointView.missing(binding.id(), binding.name(), failureCode);
        }
        if (request.fluid()) {
            return fluidView(request, asTarget);
        }
        return itemView(request, asTarget);
    }

    @Override
    public ItemStack take(MoveRequest request, String key, int amount) {
        SlotRef ref = slot(key);
        if (ref == null) {
            return null;
        }
        try {
            ItemStack stack = ref.inventory()
                .decrStackSize(ref.slot(), amount);
            markDirty(ref.inventory());
            return stack;
        } catch (RuntimeException e) {
            return null;
        }
    }

    @Override
    public int put(String key, ItemStack stack) {
        SlotRef ref = slot(key);
        if (ref == null || stack == null || stack.stackSize <= 0) {
            return 0;
        }
        try {
            IInventory inventory = ref.inventory();
            ItemStack current = inventory.getStackInSlot(ref.slot());
            if (current == null) {
                ItemStack copy = stack.copy();
                inventory.setInventorySlotContents(ref.slot(), copy);
                markDirty(inventory);
                return copy.stackSize;
            }
            if (!sameItem(current, stack)) {
                return 0;
            }
            int room = Math.min(limitOf(inventory), stack.getMaxStackSize()) - current.stackSize;
            if (room <= 0) {
                return 0;
            }
            int accepted = Math.min(room, stack.stackSize);
            current.stackSize += accepted;
            markDirty(inventory);
            return accepted;
        } catch (RuntimeException e) {
            return 0;
        }
    }

    @Override
    public FluidStack takeFluid(MoveRequest request, String key, int amount) {
        Fluid fluid = fluidOf(request.itemId());
        IFluidHandler handler = handlerOf(key);
        if (fluid == null || amount <= 0 || handler == null) {
            return null;
        }
        FluidStack wanted = new FluidStack(fluid, amount);
        for (ForgeDirection side : sides()) {
            try {
                FluidStack got = handler.drain(side, wanted, true);
                if (got != null && got.amount > 0) {
                    return got;
                }
            } catch (RuntimeException ignored) {
                // 有些实现只认特定面，换个面继续。
            }
        }
        return null;
    }

    @Override
    public int putFluid(String key, FluidStack stack) {
        IFluidHandler handler = handlerOf(key);
        if (stack == null || stack.amount <= 0 || handler == null) {
            return 0;
        }
        for (ForgeDirection side : sides()) {
            try {
                int accepted = handler.fill(side, stack, true);
                if (accepted > 0) {
                    return accepted;
                }
            } catch (RuntimeException ignored) {
                // 同上。
            }
        }
        return 0;
    }

    /** 解析方块实体与失败原因。 */
    private void resolve() {
        if (resolved) {
            return;
        }
        resolved = true;
        World world = console.getWorldObj();
        if (world == null || world.provider == null) {
            failureCode = "console_not_loaded";
            return;
        }
        if (world.provider.dimensionId != binding.dim()) {
            failureCode = "dimension_mismatch";
            return;
        }
        if (!world.blockExists(binding.x(), binding.y(), binding.z())) {
            failureCode = "unloaded";
            return;
        }
        tile = world.getTileEntity(binding.x(), binding.y(), binding.z());
        if (tile == null) {
            failureCode = "unloaded";
        }
    }

    /** 物品视图。 */
    private EndpointView itemView(MoveRequest request, boolean asTarget) {
        List<EndpointView.Position> positions = new ArrayList<>();
        IMetaTileEntity machine = metaOf(tile);
        if (machine instanceof MTEMultiBlockBase multi) {
            if (!Boolean.TRUE.equals(Reflect.boolField(multi, "mMachine"))) {
                return EndpointView.missing(binding.id(), binding.name(), "not_formed");
            }
            for (Hatched hatch : hatches(multi)) {
                boolean usable = asTarget ? hatch.inputBus() : hatch.inputBus() || hatch.outputBus();
                if (!usable) {
                    continue;
                }
                IInventory inventory = inventoryOf(hatch.hatch());
                if (inventory == null) {
                    continue;
                }
                int circuit = hatch.hatch() instanceof MTEHatchInputBus bus ? bus.getCircuitSlot() : -1;
                addRange(
                    positions,
                    inventory,
                    "h" + hatch.index() + ":",
                    0,
                    inventory.getSizeInventory(),
                    circuit,
                    request);
            }
        } else if (machine instanceof MTEBasicMachine single && tile instanceof IInventory inventory) {
            int circuit = single.getCircuitSlot();
            addRange(positions, inventory, "", single.getInputSlot(), single.mInputSlotCount, circuit, request);
            if (!asTarget) {
                addRange(
                    positions,
                    inventory,
                    "",
                    single.getOutputSlot(),
                    single.mOutputItems.length,
                    circuit,
                    request);
            }
        } else if (tile instanceof IInventory inventory) {
            addRange(positions, inventory, "", 0, inventory.getSizeInventory(), -1, request);
        }
        return new EndpointView(binding.id(), binding.name(), true, null, positions);
    }

    /** 流体视图：按仓给位置，单方块整端一个位置。 */
    private EndpointView fluidView(MoveRequest request, boolean asTarget) {
        List<EndpointView.Position> positions = new ArrayList<>();
        IMetaTileEntity machine = metaOf(tile);
        if (machine instanceof MTEMultiBlockBase multi) {
            if (!Boolean.TRUE.equals(Reflect.boolField(multi, "mMachine"))) {
                return EndpointView.missing(binding.id(), binding.name(), "not_formed");
            }
            for (Hatched hatch : hatches(multi)) {
                boolean usable = asTarget ? hatch.inputHatch() : hatch.inputHatch() || hatch.outputHatch();
                if (!usable) {
                    continue;
                }
                IFluidHandler handler = handlerOf(hatch.hatch());
                if (handler == null) {
                    continue;
                }
                addFluidPosition(positions, "h" + hatch.index(), handler, request, asTarget);
            }
        } else if (tile instanceof IFluidHandler handler) {
            addFluidPosition(positions, "fluid", handler, request, asTarget);
        }
        return new EndpointView(binding.id(), binding.name(), true, null, positions);
    }

    /** 一个流体容器摊成一个位置。 */
    private void addFluidPosition(List<EndpointView.Position> positions, String key, IFluidHandler handler,
        MoveRequest request, boolean asTarget) {
        long existing = 0L;
        long capacity = 0L;
        Content sample = null;
        Content foreign = null;
        for (FluidTankInfo tank : tanksOf(handler)) {
            if (tank == null) {
                continue;
            }
            if (tank.fluid == null) {
                capacity += tank.capacity;
                continue;
            }
            Content content = Stacks.fluid(tank.fluid);
            if (content == null) {
                capacity += tank.capacity;
                continue;
            }
            if (content.fluidId()
                .equals(request.itemId())) {
                existing += content.amount();
                capacity += Math.max(0, tank.capacity - content.amount());
                if (sample == null) {
                    sample = content;
                }
            } else if (foreign == null) {
                foreign = content;
            }
        }
        // 一个匹配的都没有、罐里却装着别的液体：把那个内容带上，规划层据此报 fluid_mismatch，
        // 而不是含糊地报「装满了」。
        Content hint = sample != null ? sample : foreign;
        positions.add(EndpointView.fluid(key, existing, asTarget ? capacity : 0L, hint));
    }

    /** 摊一段槽位。 */
    private void addRange(List<EndpointView.Position> positions, IInventory inventory, String prefix, int start,
        int count, int circuitSlot, MoveRequest request) {
        int limit = limitOf(inventory);
        for (int index = start; index < start + count; index++) {
            if (index < 0 || index >= inventory.getSizeInventory() || index == circuitSlot) {
                continue;
            }
            ItemStack stack = stackAt(inventory, index);
            Content content = Stacks.item(stack);
            boolean match = matches(content, request);
            long existing = match ? content.count() : 0L;
            long capacity;
            if (stack == null) {
                capacity = Math.min(limit, request.maxStack());
            } else if (match) {
                capacity = Math.max(0, Math.min(limit, request.maxStack()) - stack.stackSize);
            } else {
                capacity = 0L;
            }
            positions.add(EndpointView.item(prefix + index, existing, capacity, limit, content));
        }
    }

    /** 内容与请求是否同一种东西。 */
    private static boolean matches(Content content, MoveRequest request) {
        if (content == null || content.itemId() == null) {
            return false;
        }
        if (!content.itemId()
            .equals(request.itemId())) {
            return false;
        }
        String wanted = request.nbt();
        if (wanted == null || wanted.isEmpty()) {
            return true;
        }
        return wanted.equals(content.nbt());
    }

    /** 两个栈能不能合并。 */
    private static boolean sameItem(ItemStack left, ItemStack right) {
        return left.getItem() == right.getItem() && left.getItemDamage() == right.getItemDamage()
            && ItemStack.areItemStackTagsEqual(left, right);
    }

    /** 取槽位上限。 */
    private static int limitOf(IInventory inventory) {
        try {
            return Math.min(64, inventory.getInventoryStackLimit());
        } catch (RuntimeException e) {
            return 64;
        }
    }

    /** 安全取槽。 */
    private static ItemStack stackAt(IInventory inventory, int slot) {
        try {
            return inventory.getStackInSlot(slot);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** 取元实体。 */
    private static IMetaTileEntity metaOf(TileEntity tile) {
        if (tile instanceof IGregTechTileEntity gregtech) {
            return gregtech.getMetaTileEntity();
        }
        return null;
    }

    /** 仓的库存。 */
    private static IInventory inventoryOf(MetaTileEntity hatch) {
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

    /** 按位置键取一个流体容器：h1 是多方块的仓，fluid 是单方块/储罐的整端。 */
    private IFluidHandler handlerOf(String key) {
        resolve();
        if (tile == null || key == null || key.isEmpty()) {
            return null;
        }
        if ("fluid".equals(key)) {
            return tile instanceof IFluidHandler handler ? handler : null;
        }
        int index;
        try {
            index = Integer.parseInt(key.startsWith("h") ? key.substring(1) : key);
        } catch (RuntimeException e) {
            return null;
        }
        IMetaTileEntity machine = metaOf(tile);
        if (!(machine instanceof MTEMultiBlockBase multi)) {
            return null;
        }
        Hatched hatched = byIndex(hatches(multi), index);
        return hatched == null ? null : handlerOf(hatched.hatch());
    }

    /** 仓自己的流体容器。 */
    private static IFluidHandler handlerOf(MetaTileEntity hatch) {
        if (hatch == null) {
            return null;
        }
        Object hatchTile = hatch.getBaseMetaTileEntity();
        return hatchTile instanceof IFluidHandler handler ? handler : null;
    }

    /** 一个容器的罐信息。 */
    private static List<FluidTankInfo> tanksOf(IFluidHandler handler) {
        List<FluidTankInfo> tanks = new ArrayList<>();
        try {
            FluidTankInfo[] info = handler.getTankInfo(ForgeDirection.UNKNOWN);
            if (info == null) {
                return tanks;
            }
            for (FluidTankInfo tank : info) {
                if (tank != null) {
                    tanks.add(tank);
                }
            }
        } catch (RuntimeException ignored) {
            // 读不到就当作没有罐。
        }
        return tanks;
    }

    /** 六个面，用来兜底找能灌装的那一面。 */
    private static ForgeDirection[] sides() {
        return new ForgeDirection[] { ForgeDirection.UNKNOWN, ForgeDirection.UP, ForgeDirection.DOWN,
            ForgeDirection.NORTH, ForgeDirection.SOUTH, ForgeDirection.WEST, ForgeDirection.EAST };
    }

    /** 按位置键找槽。 */
    private SlotRef slot(String key) {
        resolve();
        if (tile == null || key == null || key.isEmpty()) {
            return null;
        }
        if (key.charAt(0) == 'h') {
            int colon = key.indexOf(HATCH_SEPARATOR);
            if (colon <= 1) {
                return null;
            }
            int index;
            int slot;
            try {
                index = Integer.parseInt(key.substring(1, colon));
                slot = Integer.parseInt(key.substring(colon + 1));
            } catch (RuntimeException e) {
                return null;
            }
            IMetaTileEntity machine = metaOf(tile);
            if (!(machine instanceof MTEMultiBlockBase multi)) {
                return null;
            }
            Hatched hatched = byIndex(hatches(multi), index);
            if (hatched == null) {
                return null;
            }
            IInventory inventory = inventoryOf(hatched.hatch());
            return inventory == null ? null : new SlotRef(inventory, slot);
        }
        int slot;
        try {
            slot = Integer.parseInt(key);
        } catch (RuntimeException e) {
            return null;
        }
        return tile instanceof IInventory inventory ? new SlotRef(inventory, slot) : null;
    }

    /**
     * 按仓号找仓。
     *
     * <p>
     * 仓号是探针遍历时的序号，不是列表下标——特殊仓（ME 仓、压缩总线）会被跳过但照样占号，
     * 所以必须按 {@code index} 查，不能用下标取。
     *
     * @param hatches 摊平后的仓
     * @param index   仓号
     * @return 仓；没有时为 null
     */
    private static Hatched byIndex(List<Hatched> hatches, int index) {
        for (Hatched hatch : hatches) {
            if (hatch.index() == index) {
                return hatch;
            }
        }
        return null;
    }

    /** 顺手标脏，让服务端把改动同步下去。 */
    private static void markDirty(IInventory inventory) {
        if (inventory instanceof TileEntity tileEntity) {
            tileEntity.markDirty();
        }
    }

    /** 由契约 id 取流体。 */
    private static Fluid fluidOf(String fluidId) {
        if (fluidId == null || fluidId.isEmpty()) {
            return null;
        }
        String name = fluidId.startsWith("fluid:") ? fluidId.substring("fluid:".length()) : fluidId;
        return FluidRegistry.getFluid(name);
    }

    /**
     * 摊平一个多方块的全部仓，顺序与探针一致。
     *
     * @param multi 控制器
     * @return 仓列表
     */
    private static List<Hatched> hatches(MTEMultiBlockBase multi) {
        List<Hatched> hatches = new ArrayList<>();
        int index = 0;
        index = addAll(hatches, multi.mInputBusses, index, true, false);
        index = addAll(hatches, multi.mOutputBusses, index, false, true);
        index = addAll(hatches, multi.mInputHatches, index, true, false);
        index = addAll(hatches, multi.mOutputHatches, index, false, true);
        index = addAll(hatches, multi.mEnergyHatches, index, false, false);
        index = addAll(hatches, multi.mDynamoHatches, index, false, false);
        index = addAll(hatches, multi.mMaintenanceHatches, index, false, false);
        addAll(hatches, multi.mMufflerHatches, index, false, false);
        return hatches;
    }

    /** 批量加仓；输入/输出分类由列表本身决定。 */
    private static int addAll(List<Hatched> out, List<? extends MetaTileEntity> list, int index, boolean input,
        boolean output) {
        if (list == null) {
            return index;
        }
        for (MetaTileEntity hatch : list) {
            if (hatch == null) {
                // 与探针一致：空位不占号，否则仓号会整体错位。
                continue;
            }
            int current = index++;
            if (isSpecial(hatch)) {
                // 特殊仓照样占号，只是不登记。
                continue;
            }
            boolean inputBus = input && hatch instanceof MTEHatchInputBus;
            boolean outputBus = output && hatch instanceof MTEHatchOutputBus;
            boolean inputHatch = input && hatch instanceof MTEHatchInput;
            boolean outputHatch = output && hatch instanceof MTEHatchOutput;
            out.add(new Hatched(current, hatch, inputBus, outputBus, inputHatch, outputHatch));
        }
        return index;
    }

    /**
     * 特殊仓：库存是虚拟视图，不能按普通仓读写。
     *
     * <p>
     * 只排除 ME 仓与压缩总线。四重输入仓（{@code MTEHatchMultiInput}）虽然挂四个罐，但它是正经的
     * {@code MTEHatchInput}，按仓读写完全成立，不能排除。
     */
    private static boolean isSpecial(MetaTileEntity hatch) {
        return hatch instanceof MTEHatchInputBusME || hatch instanceof MTEHatchInputME
            || hatch instanceof MTEHatchCraftingInputME
            || hatch instanceof MTEHatchInputBusCompressed
            || hatch instanceof MTEHatchOutputBusCompressed;
    }

    /** 一个槽的引用。 */
    private record SlotRef(IInventory inventory, int slot) {}

    /** 一个仓，带序号与角色。 */
    private record Hatched(int index, MetaTileEntity hatch, boolean inputBus, boolean outputBus, boolean inputHatch,
        boolean outputHatch) {}
}

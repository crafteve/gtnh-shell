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
import gregtech.api.metatileentity.implementations.MTEBasicTank;
import gregtech.api.metatileentity.implementations.MTEMultiBlockBase;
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
 * 按罐给步骤没有意义，整端就是一个位置。取的时候先走 GT 的 {@code drain}（它只认产物罐），
 * 不够的部分再从进料罐里补，见 {@link #drainFillable}。
 */
public final class BlockEndpoint implements IEndpoint {

    /** 多方块仓前缀的结束符。 */
    private static final char HATCH_SEPARATOR = ':';

    /** 单方块机器与储罐的整端流体位置键。 */
    private static final String FLUID_KEY = "fluid";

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
            int room = Math.min(MachineSlots.limitOf(inventory), stack.getMaxStackSize()) - current.stackSize;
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
        if (fluid == null || amount <= 0) {
            return null;
        }
        IFluidHandler handler = handlerOf(key);
        FluidStack got = handler == null ? null : drainHandler(handler, fluid, amount);
        int rest = amount - (got == null ? 0 : got.amount);
        if (rest <= 0) {
            return got;
        }
        FluidStack extra = drainFillable(key, fluid, rest);
        if (extra == null) {
            return got;
        }
        if (got == null) {
            return extra;
        }
        got.amount += extra.amount;
        return got;
    }

    /** 走 GT 的 {@code drain}：它只认产物罐。 */
    private static FluidStack drainHandler(IFluidHandler handler, Fluid fluid, int amount) {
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

    /**
     * 取单方块机器的进料罐。
     *
     * <p>
     * GT 的 {@code drain} 只认产物罐（单方块机器把 {@code getDrainableStack()} 指到 {@code mFluidOut}），
     * 进料罐（{@code getFillableStack()} 指到 {@code mFluid}）从接口上取不出来，哪怕罐信息里看得见。
     * 控制台是玩家的手，所以这里直接改进料罐，与物品槽不走 {@code allowPutStack} 是同一个道理。
     *
     * <p>
     * 只对单方块机器的整端 {@code fluid} 生效，且只认「进料罐与产物罐分开」的机器：储罐这类只有一个罐的，
     * {@code drain} 本来就能取，不必也不该在这里再动一次。
     *
     * @param key    位置键
     * @param fluid  要取的液体
     * @param amount 还要取多少
     * @return 取到的量；进料罐里没有这种液体时为 null
     */
    private FluidStack drainFillable(String key, Fluid fluid, int amount) {
        if (!FLUID_KEY.equals(key)) {
            return null;
        }
        MTEBasicTank tank = basicTankOf(tile);
        if (tank == null || !tank.isDrainableStackSeparate()) {
            return null;
        }
        FluidStack stored = tank.getFillableStack();
        if (stored == null || stored.amount <= 0 || stored.getFluid() != fluid) {
            return null;
        }
        int drained = Math.min(amount, stored.amount);
        FluidStack got = stored.copy();
        got.amount = drained;
        int left = stored.amount - drained;
        if (left > 0) {
            stored.amount = left;
            tank.setFillableStack(stored);
        } else {
            tank.setFillableStack(null);
        }
        tank.markDirty();
        return got;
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
        if (machine instanceof MTEMultiBlockBase multi && !Boolean.TRUE.equals(Reflect.boolField(multi, "mMachine"))) {
            return EndpointView.missing(binding.id(), binding.name(), "not_formed");
        }
        for (MachineSlots.ItemSlot slot : MachineSlots.items(tile)) {
            if (asTarget && !slot.input()) {
                continue;
            }
            if (!asTarget && !slot.input() && !slot.output()) {
                continue;
            }
            positions.add(itemPosition(slot, request));
        }
        return new EndpointView(binding.id(), binding.name(), true, null, positions);
    }

    /** 一个槽位置按请求换算成可见量与容量。 */
    private static EndpointView.Position itemPosition(MachineSlots.ItemSlot slot, MoveRequest request) {
        Content content = slot.content();
        boolean match = matches(content, request);
        long existing = match ? content.count() : 0L;
        long capacity;
        if (content == null) {
            capacity = Math.min(slot.limit(), request.maxStack());
        } else if (match) {
            capacity = Math.max(0, Math.min(slot.limit(), request.maxStack()) - content.count());
        } else {
            capacity = 0L;
        }
        return EndpointView.item(slot.key(), existing, capacity, slot.limit(), content);
    }

    /** 流体视图：按仓给位置，单方块整端一个位置。 */
    private EndpointView fluidView(MoveRequest request, boolean asTarget) {
        List<EndpointView.Position> positions = new ArrayList<>();
        IMetaTileEntity machine = metaOf(tile);
        if (machine instanceof MTEMultiBlockBase multi && !Boolean.TRUE.equals(Reflect.boolField(multi, "mMachine"))) {
            return EndpointView.missing(binding.id(), binding.name(), "not_formed");
        }
        for (MachineSlots.FluidSlot slot : MachineSlots.fluids(tile)) {
            if (asTarget && !slot.input()) {
                continue;
            }
            if (!asTarget && !slot.input() && !slot.output()) {
                continue;
            }
            IFluidHandler handler = handlerOf(slot.key());
            if (handler == null) {
                continue;
            }
            addFluidPosition(positions, slot.key(), handler, request, asTarget);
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

    /** 取元实体。 */
    private static IMetaTileEntity metaOf(TileEntity tile) {
        if (tile instanceof IGregTechTileEntity gregtech) {
            return gregtech.getMetaTileEntity();
        }
        return null;
    }

    /** 单方块机器的基类：只有它把进料罐与产物罐分开存。 */
    private static MTEBasicTank basicTankOf(TileEntity tile) {
        IMetaTileEntity machine = metaOf(tile);
        return machine instanceof MTEBasicTank tank ? tank : null;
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

    /** 按位置键取一个流体容器：h-8f3a 是多方块的仓，fluid 是单方块/储罐的整端。 */
    private IFluidHandler handlerOf(String key) {
        resolve();
        if (tile == null || key == null || key.isEmpty()) {
            return null;
        }
        if (FLUID_KEY.equals(key)) {
            return tile instanceof IFluidHandler handler ? handler : null;
        }
        IMetaTileEntity machine = metaOf(tile);
        if (!(machine instanceof MTEMultiBlockBase multi)) {
            return null;
        }
        MachineSlots.HatchRef hatched = byId(MachineSlots.hatches(multi), key);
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
            String id = key.substring(0, colon);
            int slot;
            try {
                slot = Integer.parseInt(key.substring(colon + 1));
            } catch (RuntimeException e) {
                return null;
            }
            IMetaTileEntity machine = metaOf(tile);
            if (!(machine instanceof MTEMultiBlockBase multi)) {
                return null;
            }
            MachineSlots.HatchRef hatched = byId(MachineSlots.hatches(multi), id);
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
     * 按 id 找仓。
     *
     * <p>
     * id 由坐标派生，所以这里的查找只认 id；序号会随结构重检重排，不参与寻址。
     *
     * @param hatches 摊平后的仓
     * @param id      仓 id，形如 h-8f3a
     * @return 仓；没有时为 null
     */
    private static MachineSlots.HatchRef byId(List<MachineSlots.HatchRef> hatches, String id) {
        for (MachineSlots.HatchRef hatch : hatches) {
            if (hatch.id()
                .equals(id)) {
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

    /** 一个槽的引用。 */
    private record SlotRef(IInventory inventory, int slot) {}
}

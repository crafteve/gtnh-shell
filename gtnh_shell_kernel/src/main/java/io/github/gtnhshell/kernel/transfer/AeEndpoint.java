package io.github.gtnhshell.kernel.transfer;

import java.util.List;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.FluidStack;

import appeng.api.config.Actionable;
import appeng.api.networking.IGridNode;
import appeng.api.networking.security.BaseActionSource;
import appeng.api.networking.security.IActionHost;
import appeng.api.networking.security.MachineSource;
import appeng.api.storage.IMEMonitor;
import appeng.api.storage.data.IAEFluidStack;
import appeng.api.storage.data.IAEItemStack;
import appeng.api.storage.data.IItemList;
import appeng.api.util.AECableType;
import appeng.util.item.AEFluidStack;
import appeng.util.item.AEItemStack;
import io.github.gtnhshell.kernel.ae.ConsoleGrid;
import io.github.gtnhshell.kernel.probe.Stacks;
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.Content;

/**
 * ME 网络的端点。
 *
 * <p>
 * 没有槽、没有罐，所以只有一个合成位置（键固定为 {@code ae}）：{@code existing} 是网络里符合请求的
 * 总量，{@code capacity} 靠一次模拟注入问出来——AE 的容量事先算不出来，只能问它。
 *
 * <p>
 * 取放都走 {@code extractItems} / {@code injectItems}，带机器来源；安全终端会不会拒绝由 AE 自己决定，
 * 被拒时表现为取不到、放不进，调用方据此报错。
 */
public final class AeEndpoint implements IEndpoint {

    /** ME 网络的固定 id。 */
    public static final String ID = "ae";

    /** 网络来源的显示名。 */
    public static final String NAME = "ME 网络";

    /** 合成位置的键。 */
    private static final String KEY = "ae";

    /** 控制台的网格节点。 */
    private final ConsoleGrid grid;

    /** AE 的动作来源宿主。 */
    private final IActionHost host;

    /**
     * 构造。
     *
     * @param grid 控制台的网格节点
     */
    public AeEndpoint(ConsoleGrid grid) {
        this.grid = grid;
        this.host = new IActionHost() {

            @Override
            public IGridNode getActionableNode() {
                return grid == null ? null : grid.node();
            }

            @Override
            public IGridNode getGridNode(ForgeDirection side) {
                return grid == null ? null : grid.node();
            }

            @Override
            public AECableType getCableConnectionType(ForgeDirection side) {
                return AECableType.NONE;
            }

            @Override
            public void securityBreak() {
                // 控制台没有可破的权限。
            }
        };
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public EndpointView view(MoveRequest request, boolean asTarget) {
        if (grid == null || !grid.isOnline()) {
            return EndpointView.missing(ID, NAME, "ae_offline");
        }
        if (request.fluid()) {
            return fluidView(request, asTarget);
        }
        return itemView(request, asTarget);
    }

    @Override
    public ItemStack take(MoveRequest request, String key, int amount) {
        IMEMonitor<IAEItemStack> inventory = itemInventory();
        if (inventory == null || amount <= 0) {
            return null;
        }
        IAEItemStack template = templateItem(inventory, request);
        if (template == null) {
            return null;
        }
        template.setStackSize(amount);
        IAEItemStack got = inventory.extractItems(template, Actionable.MODULATE, source());
        return got == null ? null : got.getItemStack();
    }

    @Override
    public int put(String key, ItemStack stack) {
        IMEMonitor<IAEItemStack> inventory = itemInventory();
        if (inventory == null || stack == null || stack.stackSize <= 0) {
            return 0;
        }
        IAEItemStack request = AEItemStack.create(stack);
        if (request == null) {
            return 0;
        }
        request.setStackSize(stack.stackSize);
        IAEItemStack leftover = inventory.injectItems(request, Actionable.MODULATE, source());
        return stack.stackSize - (leftover == null ? 0 : (int) leftover.getStackSize());
    }

    @Override
    public FluidStack takeFluid(MoveRequest request, String key, int amount) {
        IMEMonitor<IAEFluidStack> inventory = fluidInventory();
        if (inventory == null || amount <= 0) {
            return null;
        }
        IAEFluidStack template = templateFluid(inventory, request);
        if (template == null) {
            return null;
        }
        template.setStackSize(amount);
        IAEFluidStack got = inventory.extractItems(template, Actionable.MODULATE, source());
        return got == null ? null : got.getFluidStack();
    }

    @Override
    public int putFluid(String key, FluidStack stack) {
        IMEMonitor<IAEFluidStack> inventory = fluidInventory();
        if (inventory == null || stack == null || stack.amount <= 0) {
            return 0;
        }
        IAEFluidStack request = AEFluidStack.create(stack);
        if (request == null) {
            return 0;
        }
        request.setStackSize(stack.amount);
        IAEFluidStack leftover = inventory.injectItems(request, Actionable.MODULATE, source());
        return stack.amount - (leftover == null ? 0 : (int) leftover.getStackSize());
    }

    /** 物品视图。 */
    private EndpointView itemView(MoveRequest request, boolean asTarget) {
        IMEMonitor<IAEItemStack> inventory = itemInventory();
        if (inventory == null) {
            return EndpointView.missing(ID, NAME, "ae_offline");
        }
        IItemList<IAEItemStack> list = inventory.getStorageList();
        long existing = 0L;
        Content sample = null;
        if (list != null) {
            for (IAEItemStack stack : list) {
                Content content = contentOf(stack);
                if (content == null || !matches(content, request)) {
                    continue;
                }
                // AE 的堆栈数量是 long，ItemStack.stackSize 只有 int；按 AE 的算，否则大网络会被截断。
                existing += stack.getStackSize();
                if (sample == null) {
                    sample = content;
                }
            }
        }
        long capacity = 0L;
        if (asTarget) {
            IAEItemStack template = templateItem(inventory, request);
            if (template == null) {
                return EndpointView.missing(ID, NAME, "bad_item");
            }
            template.setStackSize(request.count());
            IAEItemStack leftover = inventory.injectItems(template, Actionable.SIMULATE, source());
            capacity = request.count() - (leftover == null ? 0L : leftover.getStackSize());
        }
        return new EndpointView(ID, NAME, true, null, List.of(EndpointView.item(KEY, existing, capacity, 64, sample)));
    }

    /** 流体视图。 */
    private EndpointView fluidView(MoveRequest request, boolean asTarget) {
        IMEMonitor<IAEFluidStack> inventory = fluidInventory();
        if (inventory == null) {
            return EndpointView.missing(ID, NAME, "ae_offline");
        }
        IItemList<IAEFluidStack> list = inventory.getStorageList();
        long existing = 0L;
        Content sample = null;
        if (list != null) {
            for (IAEFluidStack stack : list) {
                Content content = contentOf(stack);
                if (content == null || !matches(content, request)) {
                    continue;
                }
                existing += stack.getStackSize();
                if (sample == null) {
                    sample = content;
                }
            }
        }
        long capacity = 0L;
        if (asTarget) {
            IAEFluidStack template = templateFluid(inventory, request);
            if (template == null) {
                return EndpointView.missing(ID, NAME, "bad_item");
            }
            template.setStackSize(request.count());
            IAEFluidStack leftover = inventory.injectItems(template, Actionable.SIMULATE, source());
            capacity = request.count() - (leftover == null ? 0L : leftover.getStackSize());
        }
        return new EndpointView(ID, NAME, true, null, List.of(EndpointView.fluid("fluid", existing, capacity, sample)));
    }

    /** 物品库存。 */
    private IMEMonitor<IAEItemStack> itemInventory() {
        if (grid == null || !grid.isOnline() || grid.storage() == null) {
            return null;
        }
        return grid.storage()
            .getItemInventory();
    }

    /** 流体库存。 */
    private IMEMonitor<IAEFluidStack> fluidInventory() {
        if (grid == null || !grid.isOnline() || grid.storage() == null) {
            return null;
        }
        return grid.storage()
            .getFluidInventory();
    }

    /** 动作来源：冒充控制台这机器。 */
    private BaseActionSource source() {
        return new MachineSource(host);
    }

    /** 找一份符合请求的物品模板；没有就按注册名与 meta 造一个。 */
    private static IAEItemStack templateItem(IMEMonitor<IAEItemStack> inventory, MoveRequest request) {
        IItemList<IAEItemStack> list = inventory.getStorageList();
        if (list != null) {
            for (IAEItemStack stack : list) {
                Content content = contentOf(stack);
                if (content != null && matches(content, request)) {
                    return stack.copy();
                }
            }
        }
        if (request.nbt() != null && !request.nbt()
            .isEmpty()) {
            return null;
        }
        ItemStack plain = plainStack(request.itemId());
        return plain == null ? null : AEItemStack.create(plain);
    }

    /** 找一份符合请求的流体模板。 */
    private static IAEFluidStack templateFluid(IMEMonitor<IAEFluidStack> inventory, MoveRequest request) {
        IItemList<IAEFluidStack> list = inventory.getStorageList();
        if (list != null) {
            for (IAEFluidStack stack : list) {
                Content content = contentOf(stack);
                if (content != null && matches(content, request)) {
                    return stack.copy();
                }
            }
        }
        if (request.nbt() != null && !request.nbt()
            .isEmpty()) {
            return null;
        }
        String name = request.itemId()
            .startsWith("fluid:")
                ? request.itemId()
                    .substring("fluid:".length())
                : request.itemId();
        net.minecraftforge.fluids.Fluid fluid = net.minecraftforge.fluids.FluidRegistry.getFluid(name);
        if (fluid == null) {
            return null;
        }
        return AEFluidStack.create(new FluidStack(fluid, 1));
    }

    /** 由契约 id 造一个没有 NBT 的示范栈。 */
    private static ItemStack plainStack(String itemId) {
        if (itemId == null || !itemId.startsWith("item:")) {
            return null;
        }
        String rest = itemId.substring("item:".length());
        int colon = rest.lastIndexOf(':');
        if (colon <= 0) {
            return null;
        }
        String registry = rest.substring(0, colon);
        int meta;
        try {
            meta = Integer.parseInt(rest.substring(colon + 1));
        } catch (RuntimeException e) {
            return null;
        }
        Object item = Item.itemRegistry.getObject(registry);
        if (!(item instanceof Item)) {
            return null;
        }
        return new ItemStack((Item) item, 1, meta);
    }

    /** AE 物品栈转内容。 */
    private static Content contentOf(IAEItemStack stack) {
        return stack == null ? null : Stacks.item(stack.getItemStack());
    }

    /** AE 流体栈转内容。 */
    private static Content contentOf(IAEFluidStack stack) {
        return stack == null ? null : Stacks.fluid(stack.getFluidStack());
    }

    /** 内容与请求是否同一种东西。 */
    private static boolean matches(Content content, MoveRequest request) {
        String id = content.itemId() != null ? content.itemId() : content.fluidId();
        if (id == null || !id.equals(request.itemId())) {
            return false;
        }
        String wanted = request.nbt();
        if (wanted == null || wanted.isEmpty()) {
            return true;
        }
        return wanted.equals(content.nbt());
    }
}

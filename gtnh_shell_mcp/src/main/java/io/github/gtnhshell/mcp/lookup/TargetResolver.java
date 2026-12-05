package io.github.gtnhshell.mcp.lookup;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

import codechicken.nei.item.ItemFluidDisplay;
import io.github.gtnhshell.mcp.protocol.ToolExecutionException;

/**
 * 契约 id 到物品栈的还原：item:&lt;registryName&gt;[:&lt;meta&gt;] 与 fluid:&lt;名称&gt;。
 *
 * <p>
 * 流体先包成 NEI 的流体显示物品再进查询，与 find_resources 的输出格式闭环。
 * </p>
 */
public final class TargetResolver {

    /** 流体查询时使用的代表数量（毫桶）。 */
    private static final int FLUID_AMOUNT = 1000;

    /** 工具类不实例化。 */
    private TargetResolver() {}

    /**
     * 把契约 id 还原成物品栈。
     *
     * @param rawTarget 契约 id。
     * @return 物品栈。
     * @throws ToolExecutionException 格式错误或目标不存在。
     */
    public static ItemStack resolve(String rawTarget) throws ToolExecutionException {
        if (rawTarget == null) {
            throw new ToolExecutionException("bad_target", "target must be a contract id.");
        }
        String target = rawTarget.trim();
        if (target.startsWith("item:")) {
            return resolveItem(target.substring("item:".length()));
        }
        if (target.startsWith("fluid:")) {
            return resolveFluid(target.substring("fluid:".length()));
        }
        throw new ToolExecutionException(
            "bad_target",
            "target must start with item: or fluid:, e.g. item:minecraft:iron_ingot:0");
    }

    /**
     * 还原物品目标。
     *
     * @param body 去掉前缀后的内容。
     * @return 物品栈。
     * @throws ToolExecutionException 注册名不存在。
     */
    private static ItemStack resolveItem(String body) throws ToolExecutionException {
        String registry = body;
        int meta = 0;
        int lastColon = body.lastIndexOf(':');
        if (lastColon > 0) {
            String tail = body.substring(lastColon + 1);
            if (tail.matches("\\d{1,5}")) {
                registry = body.substring(0, lastColon);
                meta = Integer.parseInt(tail);
            }
        }
        Object object = Item.itemRegistry.getObject(registry);
        if (!(object instanceof Item item)) {
            throw new ToolExecutionException("bad_target", "Unknown item registry name: " + registry);
        }
        return new ItemStack(item, 1, meta);
    }

    /**
     * 还原流体目标。
     *
     * @param name 流体注册名。
     * @return 流体显示物品栈。
     * @throws ToolExecutionException 流体不存在。
     */
    private static ItemStack resolveFluid(String name) throws ToolExecutionException {
        Fluid fluid = FluidRegistry.getFluid(name);
        if (fluid == null) {
            throw new ToolExecutionException("bad_target", "Unknown fluid name: " + name);
        }
        ItemStack stack = ItemFluidDisplay.createStack(new FluidStack(fluid, FLUID_AMOUNT));
        if (stack == null) {
            throw new ToolExecutionException("bad_target", "Fluid cannot be displayed: " + name);
        }
        return stack;
    }
}

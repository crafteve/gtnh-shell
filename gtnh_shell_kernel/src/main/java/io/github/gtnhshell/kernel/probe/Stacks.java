package io.github.gtnhshell.kernel.probe;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;

import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.Content;

/**
 * 物品栈与流体栈转成纯数据。
 *
 * <p>
 * 只带真正需要的东西：注册名、显示名、数量。NBT 一律不带——体积不可控，而且 AI 用不上。
 */
public final class Stacks {

    private Stacks() {}

    /**
     * 物品注册名，带元数据的写成 注册名:元数据。
     *
     * @param stack 物品栈，可为 null
     * @return 注册名；取不到时给 unknown
     */
    public static String id(ItemStack stack) {
        if (stack == null || stack.getItem() == null) {
            return "unknown";
        }
        Object name = Item.itemRegistry.getNameForObject(stack.getItem());
        String id = name == null ? "unknown" : name.toString();
        return stack.getItemDamage() == 0 ? id : id + ":" + stack.getItemDamage();
    }

    /**
     * 物品栈转内容。
     *
     * @param stack 物品栈
     * @return 内容；栈为空时返回 null
     */
    public static Content item(ItemStack stack) {
        if (stack == null) {
            return null;
        }
        String name;
        try {
            name = stack.getDisplayName();
        } catch (RuntimeException e) {
            name = "unknown";
        }
        return Content.item(id(stack), name, stack.stackSize);
    }

    /**
     * 流体栈转内容。
     *
     * @param stack 流体栈
     * @return 内容；栈为空时返回 null
     */
    public static Content fluid(FluidStack stack) {
        if (stack == null || stack.getFluid() == null) {
            return null;
        }
        String name;
        try {
            name = stack.getFluid()
                .getLocalizedName(stack);
        } catch (RuntimeException e) {
            name = "unknown";
        }
        return Content.fluid(
            stack.getFluid()
                .getName(),
            name,
            stack.amount);
    }
}

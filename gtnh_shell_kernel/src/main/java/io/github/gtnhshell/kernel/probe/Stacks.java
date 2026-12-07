package io.github.gtnhshell.kernel.probe;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;

import io.github.gtnhshell.kernel.identity.ItemIds;
import io.github.gtnhshell.kernel.identity.NbtTokens;
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.Content;

/**
 * 物品栈与流体栈转成纯数据。
 *
 * <p>
 * 只带真正需要的东西：契约 id、显示名、数量，外加一个 NBT token。NBT 原文一律不带——体积
 * 不可控；需要区分「同一个 id 但 NBT 不同」的地方（库存、搬运）用 token 匹配。
 * 探针投影不输出 token，所以对外的探针字段没有变化。
 */
public final class Stacks {

    private Stacks() {}

    /**
     * 物品契约 id：item:注册名:元数据，元数据为零也写。
     *
     * @param stack 物品栈，可为 null
     * @return 契约 id；取不到时给 unknown
     */
    public static String id(ItemStack stack) {
        if (stack == null || stack.getItem() == null) {
            return "unknown";
        }
        Object name = Item.itemRegistry.getNameForObject(stack.getItem());
        return name == null ? "unknown" : ItemIds.item(name.toString(), stack.getItemDamage());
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
        return Content.item(id(stack), name, stack.stackSize, NbtTokens.of(stack.getTagCompound()));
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
            ItemIds.fluid(
                stack.getFluid()
                    .getName()),
            name,
            stack.amount);
    }
}

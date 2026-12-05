package io.github.gtnhshell.mcp.lookup;

import java.util.LinkedHashMap;
import java.util.Map;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraftforge.fluids.FluidStack;

import codechicken.nei.recipe.StackInfo;

/**
 * 物品栈到纯数据的转换器：只产出契约格式的 id 与显示名，不在结果里泄漏游戏对象。
 *
 * <p>
 * 契约见 docs/spec/identity-spec.md：物品 item:&lt;registryName&gt;[:&lt;meta&gt;]，流体 fluid:&lt;名称&gt;。
 * 流体显示物转成 fluid:，普通物品保留 item:；物品内部装着流体时额外给 fluid 字段。
 * </p>
 */
public final class StackCodec {

    /** 工具类不实例化。 */
    private StackCodec() {}

    /**
     * 生成排序与去重用的稳定键，不调用显示名。
     *
     * @param stack 物品栈。
     * @return 稳定键。
     */
    static String keyOf(ItemStack stack) {
        FluidStack fluid = fluidOf(stack);
        if (fluid != null) return "fluid:" + fluid.getFluid()
            .getName();
        Item item = stack.getItem();
        String registry = String.valueOf(Item.itemRegistry.getNameForObject(item));
        return LookupIds.item(registry, stack.getItemDamage());
    }

    /**
     * 把一个物品栈转成结果条目。
     *
     * @param stack 物品栈。
     * @return 结果条目：id、name，物品内含流体时带 fluid。
     */
    static Map<String, Object> describe(ItemStack stack) {
        Map<String, Object> out = new LinkedHashMap<>();
        FluidStack fluid = StackInfo.isFluidDisplayItem(stack) ? StackInfo.getFluid(stack) : null;
        if (fluid != null && fluid.getFluid() != null) {
            out.put(
                "id",
                "fluid:" + fluid.getFluid()
                    .getName());
            out.put("name", text(fluid.getLocalizedName()));
            return out;
        }
        String registry = String.valueOf(Item.itemRegistry.getNameForObject(stack.getItem()));
        out.put("id", LookupIds.item(registry, stack.getItemDamage()));
        out.put("name", text(stack.getDisplayName()));
        FluidStack contained = StackInfo.getFluid(stack);
        if (contained != null && contained.getFluid() != null) {
            out.put(
                "fluid",
                "fluid:" + contained.getFluid()
                    .getName());
        }
        return out;
    }

    /**
     * 取物品内含的流体；流体显示物与普通物品都走这一条判断。
     *
     * @param stack 物品栈。
     * @return 流体，没有则为 null。
     */
    private static FluidStack fluidOf(ItemStack stack) {
        if (!StackInfo.isFluidDisplayItem(stack)) return null;
        FluidStack fluid = StackInfo.getFluid(stack);
        return fluid == null || fluid.getFluid() == null ? null : fluid;
    }

    /**
     * 去掉格式化代码并限长。
     *
     * @param value 原始文本。
     * @return 纯文本。
     */
    private static String text(String value) {
        String plain = value == null ? "" : EnumChatFormatting.getTextWithoutFormattingCodes(value);
        if (plain == null) return "";
        return plain.length() <= 256 ? plain : plain.substring(0, 256) + "…";
    }
}

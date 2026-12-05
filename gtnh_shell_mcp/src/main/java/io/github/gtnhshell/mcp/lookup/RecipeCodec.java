package io.github.gtnhshell.mcp.lookup;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;

import codechicken.nei.PositionedStack;
import codechicken.nei.recipe.StackInfo;

/**
 * 单条配方到纯数据的物化：GT 配方走反射数据，非 GT 配方退回 NEI 槽位。
 *
 * <p>
 * 输出结构见 docs/草稿纸/02 与讨论结论：in / out 两个列表，槽位带 id、数量、催化剂标记与概率，
 * GT 配方额外带 eu、ticks、amp 与说明文字。
 * </p>
 */
final class RecipeCodec {

    /** 每条 tip 最大字符数。 */
    private static final int MAX_TIP_LENGTH = 200;

    /** 最多 tip 条数。 */
    private static final int MAX_TIPS = 5;

    /** 概率满分。 */
    private static final int CHANCE_SCALE = 10_000;

    /** 工具类不实例化。 */
    private RecipeCodec() {}

    /**
     * 物化一条配方。
     *
     * @param handler 配方处理器。
     * @param index   配方下标。
     * @return 配方数据。
     */
    static Map<String, Object> encode(codechicken.nei.recipe.IRecipeHandler handler, int index) {
        Map<String, Object> out = new LinkedHashMap<>();
        List<Map<String, Object>> inputs = new ArrayList<>();
        List<Map<String, Object>> outputs = new ArrayList<>();
        GtRecipeView gt = GtRecipeView.of(handler, index);
        if (gt != null) {
            fillGt(gt, inputs, outputs);
            Map<String, Object> meta = gtMetadata(gt);
            if (!meta.isEmpty()) out.put("gt", meta);
        } else {
            fillNei(handler, index, inputs, outputs);
        }
        out.put("in", inputs);
        out.put("out", outputs);
        return out;
    }

    /**
     * 用 GT 原始数据填输入输出。
     *
     * @param gt      GT 视图。
     * @param inputs  输入列表。
     * @param outputs 输出列表。
     */
    private static void fillGt(GtRecipeView gt, List<Map<String, Object>> inputs, List<Map<String, Object>> outputs) {
        if (gt.inputs != null) {
            for (int index = 0; index < gt.inputs.length; index++) {
                ItemStack stack = gt.inputs[index];
                if (stack == null || stack.getItem() == null) continue;
                inputs.add(itemSlot(stack, chanceAt(gt.inputChances, index), gt.nonConsumed.contains(itemKey(stack))));
            }
        }
        if (gt.fluidInputs != null) {
            for (int index = 0; index < gt.fluidInputs.length; index++) {
                FluidStack fluid = gt.fluidInputs[index];
                if (fluid == null || fluid.getFluid() == null) continue;
                inputs.add(fluidSlot(fluid, chanceAt(gt.fluidInputChances, index)));
            }
        }
        if (gt.outputs != null) {
            for (int index = 0; index < gt.outputs.length; index++) {
                ItemStack stack = gt.outputs[index];
                if (stack == null || stack.getItem() == null) continue;
                outputs.add(itemSlot(stack, chanceAt(gt.outputChances, index), false));
            }
        }
        if (gt.fluidOutputs != null) {
            for (int index = 0; index < gt.fluidOutputs.length; index++) {
                FluidStack fluid = gt.fluidOutputs[index];
                if (fluid == null || fluid.getFluid() == null) continue;
                outputs.add(fluidSlot(fluid, chanceAt(gt.fluidOutputChances, index)));
            }
        }
    }

    /**
     * 用 NEI 槽位填输入输出，没有 GT 元数据。
     *
     * @param handler 配方处理器。
     * @param index   配方下标。
     * @param inputs  输入列表。
     * @param outputs 输出列表。
     */
    private static void fillNei(codechicken.nei.recipe.IRecipeHandler handler, int index,
        List<Map<String, Object>> inputs, List<Map<String, Object>> outputs) {
        try {
            for (PositionedStack stack : handler.getIngredientStacks(index)) {
                Map<String, Object> slot = neiSlot(stack);
                if (slot != null) inputs.add(slot);
            }
            Map<String, Object> result = neiSlot(handler.getResultStack(index));
            if (result != null) outputs.add(result);
            for (PositionedStack stack : handler.getOtherStacks(index)) {
                Map<String, Object> slot = neiSlot(stack);
                if (slot != null) outputs.add(slot);
            }
        } catch (RuntimeException failure) {
            // 单个处理器取槽失败不影响其它配方。
        }
    }

    /**
     * 把 NEI 槽位转成条目。
     *
     * @param positioned NEI 槽位。
     * @return 条目；空槽返回 null。
     */
    private static Map<String, Object> neiSlot(PositionedStack positioned) {
        if (positioned == null) return null;
        ItemStack stack = positioned.item;
        if (stack == null || stack.getItem() == null) return null;
        FluidStack fluid = StackInfo.isFluidDisplayItem(stack) ? StackInfo.getFluid(stack) : null;
        Map<String, Object> slot;
        if (fluid != null && fluid.getFluid() != null) {
            slot = fluidSlot(fluid, positioned.getChance());
        } else {
            slot = itemSlot(stack, positioned.getChance(), false);
        }
        return slot;
    }

    /**
     * 构造物品条目。
     *
     * @param stack    物品栈。
     * @param chance   概率。
     * @param catalyst 是否为不消耗输入。
     * @return 条目。
     */
    private static Map<String, Object> itemSlot(ItemStack stack, int chance, boolean catalyst) {
        Map<String, Object> slot = new LinkedHashMap<>();
        slot.put(
            "id",
            LookupIds.item(String.valueOf(Item.itemRegistry.getNameForObject(stack.getItem())), stack.getItemDamage()));
        slot.put("name", text(stack.getDisplayName()));
        if (stack.stackSize > 1) slot.put("n", stack.stackSize);
        if (catalyst) slot.put("catalyst", true);
        putChance(slot, chance);
        return slot;
    }

    /**
     * 构造流体条目。
     *
     * @param fluid  流体栈。
     * @param chance 概率。
     * @return 条目。
     */
    private static Map<String, Object> fluidSlot(FluidStack fluid, int chance) {
        Map<String, Object> slot = new LinkedHashMap<>();
        slot.put(
            "id",
            LookupIds.fluid(
                fluid.getFluid()
                    .getName()));
        slot.put(
            "name",
            text(
                fluid.getFluid()
                    .getLocalizedName()));
        slot.put("n", fluid.amount);
        putChance(slot, chance);
        return slot;
    }

    /**
     * 去掉格式化代码并限长。
     *
     * @param value 原始文本。
     * @return 纯文本。
     */
    private static String text(String value) {
        String plain = value == null ? "" : net.minecraft.util.EnumChatFormatting.getTextWithoutFormattingCodes(value);
        if (plain == null) return "";
        return plain.length() <= 128 ? plain : plain.substring(0, 128) + "…";
    }

    /**
     * 写入非满分概率。
     *
     * @param slot   条目。
     * @param chance 10000 制概率。
     */
    private static void putChance(Map<String, Object> slot, int chance) {
        if (chance <= 0 || chance >= CHANCE_SCALE) return;
        double percent = chance / 100.0;
        slot.put("p", percent == Math.rint(percent) ? Integer.valueOf((int) percent) : Double.valueOf(percent));
    }

    /**
     * 取概率数组里的值。
     *
     * @param chances 概率数组。
     * @param index   下标。
     * @return 概率；越界返回满分。
     */
    private static int chanceAt(int[] chances, int index) {
        return chances == null || index < 0 || index >= chances.length ? CHANCE_SCALE : chances[index];
    }

    /**
     * 物品的 id:meta 键。
     *
     * @param stack 物品栈。
     * @return 键。
     */
    private static String itemKey(ItemStack stack) {
        return Item.itemRegistry.getNameForObject(stack.getItem()) + ":" + stack.getItemDamage();
    }

    /**
     * 构造 GT 元数据。
     *
     * @param gt GT 视图。
     * @return 元数据；没有内容返回空表。
     */
    private static Map<String, Object> gtMetadata(GtRecipeView gt) {
        Map<String, Object> meta = new LinkedHashMap<>();
        if (gt.eu != 0) meta.put("eu", gt.eu);
        if (gt.ticks != 0) meta.put("ticks", gt.ticks);
        if (gt.amp > 0) meta.put("amp", gt.amp);
        List<String> tips = tips(gt.tips);
        // 超净间/低重力这类条件不在 neiDesc 里，是 mSpecialItems 特殊槽位，补成文字。
        if (gt.specialItem != null && tips.size() < MAX_TIPS) {
            String special = gt.specialItem.getDisplayName();
            if (special != null && !special.trim()
                .isEmpty()) {
                tips.add(special.trim());
            }
        }
        // mSpecialValue 分段：负数表示特殊条件，正数表示热量（工业高炉）。
        String condition = specialCondition(gt);
        if (condition != null && tips.size() < MAX_TIPS) {
            tips.add(condition);
        }
        if (!tips.isEmpty()) meta.put("tips", tips);
        return meta;
    }

    /**
     * 把 GT 的 mSpecialValue 翻译成人类可读的条件文字。
     *
     * <p>
     * 取值与 GT 的 DefaultSpecialValueFormatter 保持一致：-100 低重力、-200 超净间、
     * -201 装配线扫描、-300 超净间加低重力、-400 已废弃；正数才是热量需求。
     * 超净间与低重力的开关由 GTProxy 决定，关掉时 GT 自己不显示提示，这里也不显示。
     * </p>
     *
     * @param gt GT 视图。
     * @return 条件文字；没有条件返回 null。
     */
    private static String specialCondition(GtRecipeView gt) {
        switch (gt.specialValue) {
            case -100:
                return gt.lowGravityEnabled ? "需要低重力" : null;
            case -200:
                return gt.cleanroomEnabled ? "需要超净间" : null;
            case -201:
                return "需要装配线扫描";
            case -300:
                return gt.cleanroomEnabled ? "需要超净间与低重力" : null;
            case -400:
                return "已废弃配方";
            default:
                return gt.specialValue > 0 ? "需要热量 " + gt.specialValue + " K" : null;
        }
    }

    /**
     * 截断说明文字。
     *
     * @param raw 原始说明。
     * @return 说明列表。
     */
    private static List<String> tips(String[] raw) {
        List<String> tips = new ArrayList<>();
        if (raw == null) return tips;
        for (String tip : raw) {
            if (tip == null || tip.trim()
                .isEmpty()) continue;
            String value = tip.trim();
            if (value.length() > MAX_TIP_LENGTH) value = value.substring(0, MAX_TIP_LENGTH) + "…";
            tips.add(value);
            if (tips.size() >= MAX_TIPS) break;
        }
        return tips;
    }
}

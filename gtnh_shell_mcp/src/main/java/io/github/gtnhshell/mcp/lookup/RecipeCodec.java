package io.github.gtnhshell.mcp.lookup;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;

import codechicken.nei.PositionedStack;
import codechicken.nei.recipe.IRecipeHandler;
import codechicken.nei.recipe.StackInfo;

/**
 * 单条配方到纯数据的物化：输入统一走 NEI 槽位，输出按配方来源走 GT 反射或 NEI。
 *
 * <p>
 * 输出结构见 docs/草稿纸/02、docs/04 与讨论结论：in / out 两个列表，槽位带 id、数量、催化剂标记、
 * 候选列表（any / anyTotal）与概率，GT 配方额外带 eu、ticks、amp 与说明文字。
 * 输入为什么必须走 NEI、输出为什么必须留 GT，见 fillGt 的说明。
 * </p>
 */
final class RecipeCodec {

    /** 每条 tip 最大字符数。 */
    private static final int MAX_TIP_LENGTH = 200;

    /** 最多 tip 条数。 */
    private static final int MAX_TIPS = 5;

    /** 概率满分。 */
    private static final int CHANCE_SCALE = 10_000;

    /** GT 编程电路的注册名；只有数量为 0 时代表非消耗的选路槽，数量大于 0 仍是真实物料。 */
    private static final String ROUTING_CIRCUIT_ID = "gregtech:gt.integrated_circuit";

    /** 一个槽位最多列出多少个候选。 */
    private static final int MAX_CANDIDATES = 16;

    /** 工具类不实例化。 */
    private RecipeCodec() {}

    /**
     * 物化一条配方。
     *
     * @param handler 配方处理器。
     * @param index   配方下标。
     * @return 配方数据。
     */
    static Map<String, Object> encode(IRecipeHandler handler, int index) {
        Map<String, Object> out = new LinkedHashMap<>();
        List<Map<String, Object>> inputs = new ArrayList<>();
        List<Map<String, Object>> outputs = new ArrayList<>();
        try {
            appendSlots(handler.getIngredientStacks(index), inputs);
        } catch (RuntimeException failure) {
            discardPartial(out, inputs, "inputError", failure);
        }
        try {
            GtRecipeView gt = GtRecipeView.of(handler, index);
            if (gt != null) {
                fillGt(gt, outputs);
                Map<String, Object> meta = gtMetadata(gt);
                if (!meta.isEmpty()) out.put("gt", meta);
            } else {
                Map<String, Object> result = neiSlot(handler.getResultStack(index));
                if (result != null) outputs.add(result);
                appendSlots(handler.getOtherStacks(index), outputs);
            }
        } catch (ReflectiveOperationException | RuntimeException failure) {
            discardPartial(out, outputs, "outputError", failure);
        }
        out.put("in", inputs);
        out.put("out", outputs);
        return out;
    }

    /** 只丢弃读取失败一侧的残缺槽位，保留另一侧供定位，不允许按残缺数量比价。 */
    static void discardPartial(Map<String, Object> recipe, List<Map<String, Object>> slots, String key,
        Exception failure) {
        slots.clear();
        recipe.put("incomplete", true);
        recipe.put(
            key,
            failure.getClass()
                .getSimpleName());
    }

    /**
     * 用 GT 原始数据填输出。
     *
     * <p>
     * 输入必须走 NEI：GT 的通配（如「任意 EV 电路板」）在 mInputs 里只剩一个代表物品，
     * 真正的候选展开在 NEI 的 PositionedStack.items 里。输出必须留 GT：NEI 会把物品输出与流体输出
     * 混在其它槽里、还会因布局截断（实测珠海渔场 31 个输出只剩 25 个），所以输出照旧读 mOutputs。
     * </p>
     *
     * @param gt      GT 视图。
     * @param outputs 输出列表。
     */
    private static void fillGt(GtRecipeView gt, List<Map<String, Object>> outputs) {
        if (gt.outputs != null) {
            for (int slot = 0; slot < gt.outputs.length; slot++) {
                ItemStack stack = gt.outputs[slot];
                if (stack == null || stack.getItem() == null) continue;
                outputs.add(itemSlot(Collections.singletonList(stack), chanceAt(gt.outputChances, slot), false, false));
            }
        }
        if (gt.fluidOutputs != null) {
            for (int slot = 0; slot < gt.fluidOutputs.length; slot++) {
                FluidStack fluid = gt.fluidOutputs[slot];
                if (fluid == null || fluid.getFluid() == null) continue;
                outputs.add(fluidSlot(Collections.singletonList(fluid), chanceAt(gt.fluidOutputChances, slot)));
            }
        }
    }

    /** 空槽不占材料，读取异常由调用方标记，不能把半份配方当作完整用量。 */
    private static void appendSlots(Iterable<PositionedStack> stacks, List<Map<String, Object>> slots) {
        for (PositionedStack stack : stacks) {
            Map<String, Object> slot = neiSlot(stack);
            if (slot != null) slots.add(slot);
        }
    }

    /**
     * 把 NEI 槽位转成条目。
     *
     * <p>
     * 真数据在 PositionedStack.items（全部候选），item 只是 compatibility dummy（当前渲染的那一个）。
     * 候选按「注册名:meta」归并：实测 662 个候选常常只有 NBT 不同，而 NEI 自己判「包含」用的也是
     * areStacksSameTypeCrafting（同 id:meta 任意 NBT 视为同一物品），所以归并才是配方语义。
     * </p>
     *
     * @param positioned NEI 槽位。
     * @return 条目；空槽返回 null。
     */
    private static Map<String, Object> neiSlot(PositionedStack positioned) {
        if (positioned == null) return null;
        ItemStack[] raw = positioned.items;
        if (raw == null || raw.length == 0) return null;
        List<ItemStack> present = new ArrayList<>(raw.length);
        for (ItemStack stack : raw) {
            if (stack == null || stack.getItem() == null) continue;
            present.add(stack);
        }
        if (present.isEmpty()) return null;
        List<FluidStack> fluids = new ArrayList<>(present.size());
        boolean allFluids = true;
        for (ItemStack stack : present) {
            FluidStack fluid = StackInfo.isFluidDisplayItem(stack) ? StackInfo.getFluid(stack) : null;
            if (fluid == null || fluid.getFluid() == null) {
                allFluids = false;
                break;
            }
            fluids.add(fluid);
        }
        if (allFluids) {
            List<String> keys = new ArrayList<>(fluids.size());
            for (FluidStack fluid : fluids) {
                keys.add(
                    LookupIds.fluid(
                        fluid.getFluid()
                            .getName()));
            }
            List<Integer> firstIndexes = SlotCandidates.firstOccurrences(keys);
            List<FluidStack> accepted = new ArrayList<>(firstIndexes.size());
            for (int index : firstIndexes) accepted.add(fluids.get(index));
            return fluidSlot(accepted, positioned.getChance());
        }
        // 混合槽（既有物品又有流体展示物）理论上不该出现；按物品处理是为了保住原有候选展开，
        // 且流体的数量语义与物品 stackSize 不同，混在一起无法安全归并。
        List<String> keys = new ArrayList<>(present.size());
        for (ItemStack stack : present) {
            keys.add(itemKey(stack));
        }
        List<Integer> firstIndexes = SlotCandidates.firstOccurrences(keys);
        List<ItemStack> accepted = new ArrayList<>(firstIndexes.size());
        for (int index : firstIndexes) accepted.add(present.get(index));
        ItemStack first = accepted.get(0);
        boolean routingCircuit = true;
        for (ItemStack candidate : accepted) {
            String itemId = String.valueOf(Item.itemRegistry.getNameForObject(candidate.getItem()));
            if (!isRoutingCircuit(itemId, candidate.stackSize)) {
                routingCircuit = false;
                break;
            }
        }
        return itemSlot(accepted, positioned.getChance(), first.stackSize == 0, routingCircuit);
    }

    /**
     * 判断输入候选是否明确是 GT 编程电路的非消耗选路槽。
     *
     * <p>
     * GT 用 stackSize 为 0 的编程电路表示配方对电路号的条件。只认注册名与零数量同时成立：
     * 数量大于 0 的同一物品是真实消耗件，其它零数量展示物（模具等）只算普通 catalyst。
     * </p>
     *
     * @param itemId    物品注册名
     * @param stackSize 候选堆叠数量
     * @return 是非消耗的编程电路选路槽时返回 true
     */
    static boolean isRoutingCircuit(String itemId, int stackSize) {
        return stackSize == 0 && ROUTING_CIRCUIT_ID.equals(itemId);
    }

    /**
     * 构造物品槽位。
     *
     * <p>
     * 一个槽位就是「这一格接受下列任意一种」：候选之间没有优先级，也没有主次之分，
     * 所以统一写成平级的 any 数组，单候选也是长度 1 的数组，不引入「单候选走 id、多候选走 any」的第二形状。
     * </p>
     *
     * @param accepted       归并后的候选，第一个的顺序决定数量与催化剂判定。
     * @param chance         概率。
     * @param catalyst       是否为不消耗输入。
     * @param routingCircuit 是否明确是 GT 编程电路的非消耗选路槽。
     * @return 槽位。
     */
    private static Map<String, Object> itemSlot(List<ItemStack> accepted, int chance, boolean catalyst,
        boolean routingCircuit) {
        Map<String, Object> slot = new LinkedHashMap<>();
        slot.put("any", anyOf(accepted));
        int size = accepted.get(0).stackSize;
        if (size > 1) slot.put("n", size);
        if (catalyst) slot.put("catalyst", true);
        if (routingCircuit) slot.put("routingCircuit", true);
        putChance(slot, chance);
        if (accepted.size() > MAX_CANDIDATES) slot.put("anyTotal", accepted.size());
        return slot;
    }

    /**
     * 把候选写成 any 数组，最多列 MAX_CANDIDATES 个。
     *
     * @param accepted 归并后的候选。
     * @return 候选条目列表。
     */
    private static List<Map<String, Object>> anyOf(List<ItemStack> accepted) {
        List<Map<String, Object>> any = new ArrayList<>();
        for (int index = 0; index < accepted.size() && index < MAX_CANDIDATES; index++) {
            ItemStack stack = accepted.get(index);
            Map<String, Object> candidate = new LinkedHashMap<>();
            candidate.put(
                "id",
                LookupIds
                    .item(String.valueOf(Item.itemRegistry.getNameForObject(stack.getItem())), stack.getItemDamage()));
            candidate.put("name", text(stack.getDisplayName()));
            any.add(candidate);
        }
        return any;
    }

    /**
     * 构造流体槽位。
     *
     * <p>
     * 与物品槽位同一语义：一个槽位就是「这一格接受下列任意一种」，液体候选同样没有主次之分，
     * 单候选也是长度 1 的 any 数组。{@code n} 取第一个候选的 mB 数量；流体没有 stackSize，
     * 因此不写 catalyst。
     * </p>
     *
     * @param accepted 按 fluid id 归并后的候选，第一个的 mB 数量作为槽位数量。
     * @param chance   概率。
     * @return 槽位。
     */
    private static Map<String, Object> fluidSlot(List<FluidStack> accepted, int chance) {
        Map<String, Object> slot = new LinkedHashMap<>();
        slot.put("any", anyFluidOf(accepted));
        slot.put("n", accepted.get(0).amount);
        putChance(slot, chance);
        if (accepted.size() > MAX_CANDIDATES) slot.put("anyTotal", accepted.size());
        return slot;
    }

    /**
     * 把流体候选写成 any 数组，最多列 MAX_CANDIDATES 个。
     *
     * @param accepted 归并后的候选。
     * @return 候选条目列表。
     */
    private static List<Map<String, Object>> anyFluidOf(List<FluidStack> accepted) {
        List<Map<String, Object>> any = new ArrayList<>();
        for (int index = 0; index < accepted.size() && index < MAX_CANDIDATES; index++) {
            FluidStack fluid = accepted.get(index);
            Map<String, Object> candidate = new LinkedHashMap<>();
            candidate.put(
                "id",
                LookupIds.fluid(
                    fluid.getFluid()
                        .getName()));
            candidate.put(
                "name",
                text(
                    fluid.getFluid()
                        .getLocalizedName()));
            any.add(candidate);
        }
        return any;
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
        if (gt.specialItem != null) {
            String special = gt.specialItem.getDisplayName();
            if (special != null && !special.trim()
                .isEmpty()) {
                meta.put("specialItem", text(special.trim()));
            }
        }
        // mSpecialValue 分段：负数表示特殊条件，正数表示热量（工业高炉）。
        String condition = specialCondition(gt);
        if (condition != null) meta.put("condition", condition);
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

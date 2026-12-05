package io.github.gtnhshell.mcp.lookup;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;

import codechicken.nei.recipe.IRecipeHandler;
import codechicken.nei.recipe.TemplateRecipeHandler;

/**
 * 反射读取 GT 配方对象：不编译依赖 GT，GT 缺席时返回 null 由调用方退回 NEI 数据。
 *
 * <p>
 * 只读 GTNEIDefaultHandler$CachedDefaultRecipe.mRecipe 与 RecipeMap 的安数、不消耗输入集合，
 * 不触发任何机器逻辑。
 * </p>
 */
final class GtRecipeView {

    /** GT 缓存配方类名。 */
    private static final String CACHED_CLASS = "gregtech.nei.GTNEIDefaultHandler$CachedDefaultRecipe";

    /** 反射字段缓存。 */
    private static final Map<String, Field> FIELDS = new HashMap<>();

    /** 反射方法缓存。 */
    private static final Map<String, Method> METHODS = new HashMap<>();

    /** GT 配方对象。 */
    final Object recipe;

    /** 每 tick 消耗 EU。 */
    final int eu;

    /** 持续 tick 数。 */
    final int ticks;

    /** 电流安数。 */
    final int amp;

    /** NEI 里显示的说明文字。 */
    final String[] tips;

    /** 输入物品。 */
    final ItemStack[] inputs;

    /** 输出物品。 */
    final ItemStack[] outputs;

    /** 输入流体。 */
    final FluidStack[] fluidInputs;

    /** 输出流体。 */
    final FluidStack[] fluidOutputs;

    /** 输入概率（10000 制）。 */
    final int[] inputChances;

    /** 输出概率（10000 制）。 */
    final int[] outputChances;

    /** 输入流体概率（10000 制）。 */
    final int[] fluidInputChances;

    /** 输出流体概率（10000 制）。 */
    final int[] fluidOutputChances;

    /** 不消耗输入（催化剂）的 id:meta 集合。 */
    final Set<String> nonConsumed;

    /** 特殊条件物品，GT 用 mSpecialItems 表示，超净间与低重力都走这里。 */
    final ItemStack specialItem;

    /**
     * 特殊数值需求，GT 用 mSpecialValue 表示。
     *
     * <p>
     * 语义是分段的：-100 低重力、-200 超净间、-201 装配线扫描、-300 超净间加低重力、-400 已废弃；
     * 正数才是热量（工业高炉），由 HeatingCoilSpecialValueFormatter 显示成「需要 XXX K」。
     * </p>
     */
    final int specialValue;

    /** 全局是否启用超净间（GTProxy.mEnableCleanroom），关闭时 GT 不显示超净间提示。 */
    final boolean cleanroomEnabled;

    /** 全局是否启用低重力（GTProxy.mLowGravProcessing）。 */
    final boolean lowGravityEnabled;

    /**
     * 构造视图。
     *
     * @param recipe             GT 配方对象。
     * @param eu                 每 tick EU。
     * @param ticks              持续 tick。
     * @param amp                电流安数。
     * @param tips               说明文字。
     * @param inputs             输入物品。
     * @param outputs            输出物品。
     * @param fluidInputs        输入流体。
     * @param fluidOutputs       输出流体。
     * @param inputChances       输入概率。
     * @param outputChances      输出概率。
     * @param fluidInputChances  输入流体概率。
     * @param fluidOutputChances 输出流体概率。
     * @param nonConsumed        不消耗输入集合。
     * @param specialItem        特殊条件物品。
     * @param specialValue       特殊数值需求。
     */
    private GtRecipeView(Object recipe, int eu, int ticks, int amp, String[] tips, ItemStack[] inputs,
        ItemStack[] outputs, FluidStack[] fluidInputs, FluidStack[] fluidOutputs, int[] inputChances,
        int[] outputChances, int[] fluidInputChances, int[] fluidOutputChances, Set<String> nonConsumed,
        ItemStack specialItem, int specialValue, boolean cleanroomEnabled, boolean lowGravityEnabled) {
        this.recipe = recipe;
        this.eu = eu;
        this.ticks = ticks;
        this.amp = amp;
        this.tips = tips;
        this.inputs = inputs;
        this.outputs = outputs;
        this.fluidInputs = fluidInputs;
        this.fluidOutputs = fluidOutputs;
        this.inputChances = inputChances;
        this.outputChances = outputChances;
        this.fluidInputChances = fluidInputChances;
        this.fluidOutputChances = fluidOutputChances;
        this.nonConsumed = nonConsumed;
        this.specialItem = specialItem;
        this.specialValue = specialValue;
        this.cleanroomEnabled = cleanroomEnabled;
        this.lowGravityEnabled = lowGravityEnabled;
    }

    /**
     * 尝试从 handler 的缓存配方里读出 GT 配方。
     *
     * @param handler 配方处理器。
     * @param index   配方下标。
     * @return 视图；不是 GT 配方时返回 null。
     */
    static GtRecipeView of(IRecipeHandler handler, int index) {
        if (!(handler instanceof TemplateRecipeHandler template)) return null;
        List<?> cachedRecipes = template.arecipes;
        if (index < 0 || index >= cachedRecipes.size()) return null;
        Object cached = cachedRecipes.get(index);
        if (cached == null || !CACHED_CLASS.equals(
            cached.getClass()
                .getName())) {
            return null;
        }
        Object recipe = value(cached, "mRecipe");
        if (recipe == null) return null;
        try {
            Object recipeMap = invoke(handler, "getRecipeMap");
            int amp = recipeMap == null ? 0 : number(invoke(recipeMap, "getAmperage"));
            Set<String> nonConsumed = new HashSet<>();
            if (recipeMap != null) {
                Object set = invoke(recipeMap, "getNonConsumedInputItemIds");
                if (set instanceof Collection<?>collection) {
                    for (Object itemId : collection) {
                        Object stack = invoke(itemId, "getItemStack");
                        if (stack instanceof ItemStack itemStack && itemStack.getItem() != null) {
                            nonConsumed.add(
                                Item.itemRegistry.getNameForObject(itemStack.getItem()) + ":"
                                    + itemStack.getItemDamage());
                        }
                    }
                }
            }
            Object tipsValue = invoke(recipe, "getNeiDesc");
            String[] tips = tipsValue instanceof String[]array ? array : null;
            // 超净间与低重力不写在 neiDesc 里，而是塞进 mSpecialItems 当特殊槽位，NEI 用文字渲染。
            Object specialRaw = value(recipe, "mSpecialItems");
            ItemStack specialItem = specialRaw instanceof ItemStack stack && stack.getItem() != null ? stack : null;
            // mSpecialValue 是分段语义：负数表示特殊条件（超净间/低重力/装配线扫描），正数才是热量。
            int specialValue = number(value(recipe, "mSpecialValue"));
            return new GtRecipeView(
                recipe,
                number(value(recipe, "mEUt")),
                number(value(recipe, "mDuration")),
                amp,
                tips,
                (ItemStack[]) value(recipe, "mInputs"),
                (ItemStack[]) value(recipe, "mOutputs"),
                (FluidStack[]) value(recipe, "mFluidInputs"),
                (FluidStack[]) value(recipe, "mFluidOutputs"),
                (int[]) value(recipe, "mInputChances"),
                (int[]) value(recipe, "mOutputChances"),
                (int[]) value(recipe, "mFluidInputChances"),
                (int[]) value(recipe, "mFluidOutputChances"),
                nonConsumed,
                specialItem,
                specialValue,
                proxyFlag("mEnableCleanroom"),
                proxyFlag("mLowGravProcessing"));
        } catch (ReflectiveOperationException | RuntimeException failure) {
            return null;
        }
    }

    /**
     * 读 GTProxy 上的布尔开关。
     *
     * <p>
     * 这两个字段是实例字段、挂在 gregtech.GTMod.proxy 上，不是静态字段；
     * 先取静态 proxy 再读实例字段，读不到按关闭处理。
     * </p>
     *
     * @param fieldName 字段名。
     * @return 字段值；读不到返回 false。
     */
    private static boolean proxyFlag(String fieldName) {
        try {
            Class<?> gtMod = Class.forName("gregtech.GTMod", false, GtRecipeView.class.getClassLoader());
            Object proxy = gtMod.getField("proxy")
                .get(null);
            if (proxy == null) return false;
            Field field = proxy.getClass()
                .getField(fieldName);
            return field.getBoolean(proxy);
        } catch (ReflectiveOperationException | RuntimeException failure) {
            return false;
        }
    }

    /**
     * 取字段值。
     *
     * @param target 目标对象。
     * @param name   字段名。
     * @return 字段值；取不到返回 null。
     */
    private static Object value(Object target, String name) {
        if (target == null) return null;
        try {
            Field field = field(target.getClass(), name);
            return field == null ? null : field.get(target);
        } catch (IllegalAccessException | RuntimeException failure) {
            return null;
        }
    }

    /**
     * 调用无参方法。
     *
     * @param target 目标对象。
     * @param name   方法名。
     * @return 返回值；取不到返回 null。
     * @throws ReflectiveOperationException 反射失败。
     */
    private static Object invoke(Object target, String name) throws ReflectiveOperationException {
        if (target == null) return null;
        Method method = method(target.getClass(), name);
        return method == null ? null : method.invoke(target);
    }

    /**
     * 取数字字段。
     *
     * @param value 原值。
     * @return 整数；非数字返回 0。
     */
    private static int number(Object value) {
        return value instanceof Number number ? number.intValue() : 0;
    }

    /**
     * 取缓存的字段。
     *
     * @param type 类。
     * @param name 字段名。
     * @return 字段；不存在返回 null。
     */
    private static Field field(Class<?> type, String name) {
        String key = type.getName() + "#" + name;
        if (FIELDS.containsKey(key)) return FIELDS.get(key);
        try {
            Field found = type.getField(name);
            FIELDS.put(key, found);
            return found;
        } catch (NoSuchFieldException | RuntimeException failure) {
            FIELDS.put(key, null);
            return null;
        }
    }

    /**
     * 取缓存的方法。
     *
     * @param type 类。
     * @param name 方法名。
     * @return 方法；不存在返回 null。
     */
    private static Method method(Class<?> type, String name) {
        String key = type.getName() + "#" + name;
        if (METHODS.containsKey(key)) return METHODS.get(key);
        try {
            Method found = type.getMethod(name);
            METHODS.put(key, found);
            return found;
        } catch (NoSuchMethodException | RuntimeException failure) {
            METHODS.put(key, null);
            return null;
        }
    }
}

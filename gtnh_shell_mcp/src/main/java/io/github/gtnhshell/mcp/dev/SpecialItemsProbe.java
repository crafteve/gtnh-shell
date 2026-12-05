package io.github.gtnhshell.mcp.dev;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import codechicken.nei.ItemList;
import codechicken.nei.recipe.GuiCraftingRecipe;
import codechicken.nei.recipe.GuiUsageRecipe;
import codechicken.nei.recipe.IRecipeHandler;
import codechicken.nei.recipe.TemplateRecipeHandler;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * 开发期探针：抽样统计各类 NEI 配方里「空槽位」「特殊条件槽」「热量需求」的占比。
 *
 * <p>
 * 直接遍历静态处理器列表只能拿到类型名（模板 handler 未装载配方时 numRecipes 为 0），
 * 所以改为抽样：取固定样本物品逐个跑 R/U，让 NEI 把配方真正装进去再统计。
 * </p>
 *
 * <p>
 * 只在设置系统属性 gtnhshell.specialProbe 时启用，正式游戏不设置就完全不干活。输出行以 [sp] 开头。
 * </p>
 */
@SideOnly(Side.CLIENT)
public final class SpecialItemsProbe {

    /** 开关属性名。 */
    public static final String PROPERTY = "gtnhshell.specialProbe";

    /** 日志。 */
    private static final Logger LOG = LogManager.getLogger("gtnh_shell_mcp");

    /** GT 缓存配方类名。 */
    private static final String CACHED_CLASS = "gregtech.nei.GTNEIDefaultHandler$CachedDefaultRecipe";

    /** 每类最多打印多少条明细。 */
    private static final int MAX_PRINT = 30;

    /** 全量抽样时每多少个物品取一个。 */
    private static final int STRIDE = 400;

    /** 单次扫描最多处理多少个样本，防止卡住主线程。 */
    private static final int MAX_SAMPLES = 80;

    /** 工具类不实例化。 */
    private SpecialItemsProbe() {}

    /**
     * 按属性决定是否挂上监听；属性为空时什么都不做。
     */
    public static void init() {
        if (System.getProperty(PROPERTY, "")
            .trim()
            .isEmpty()) {
            return;
        }
        FMLCommonHandler.instance()
            .bus()
            .register(new Listener());
        LOG.info("[sp] 特殊配方探针已注册，等物品表与世界就绪。");
    }

    /** 单个类型的统计。 */
    private static final class Stat {

        /** 配方总数。 */
        long total;

        /** 输入与输出都空的配方数。 */
        long empty;

        /** 带特殊条件槽（超净间、低重力等）的配方数。 */
        long special;

        /** 带热量需求的配方数。 */
        long heat;

        /** 带特殊条件标记（mSpecialValue 为负数）的配方数。 */
        long condition;
    }

    /** 客户端 tick 监听：物品表与世界就绪后扫一遍。 */
    public static final class Listener {

        /** 就绪后等多少 tick 再扫。 */
        private static final int WARMUP_TICKS = 100;

        private int ticks;
        private boolean finished;
        private List<ItemStack> samples;
        private int cursor;
        private Map<String, Stat> stats;

        /**
         * 客户端 tick。
         *
         * @param event tick 事件。
         */
        @SubscribeEvent
        public void onClientTick(TickEvent.ClientTickEvent event) {
            if (event.phase != TickEvent.Phase.END || finished) return;
            Minecraft minecraft = Minecraft.getMinecraft();
            if (minecraft == null || minecraft.theWorld == null || !ItemList.loadFinished) return;
            if (++ticks < WARMUP_TICKS) return;
            if (samples == null) {
                samples = buildSamples();
                stats = new LinkedHashMap<>();
                LOG.info("[sp] 样本 {} 个，开始分 tick 扫描。", samples.size());
                return;
            }
            // 每 tick 只跑一个样本，避免一次性扫完把主线程卡死。
            if (cursor < samples.size()) {
                ItemStack stack = samples.get(cursor++);
                scanOne(GuiCraftingRecipe.getCraftingHandlers("item", stack), "R", stats);
                scanOne(GuiUsageRecipe.getUsageHandlers("item", stack), "U", stats);
                return;
            }
            finished = true;
            report();
        }

        /** 输出汇总。 */
        private void report() {
            long total = 0;
            long empty = 0;
            long special = 0;
            long heat = 0;
            for (Stat stat : stats.values()) {
                total += stat.total;
                empty += stat.empty;
                special += stat.special;
                heat += stat.heat;
            }
            LOG.info(
                "[sp] 汇总：类型 {} 个，配方 {} 条，空槽位 {} 条，特殊条件槽 {} 条，热量需求 {} 条。",
                stats.size(),
                total,
                empty,
                special,
                heat);

            // 用户要的核心产出：无输入输出的纯画图配方类型，全量列出，不截断。
            int graphicTypes = 0;
            long graphicRecipes = 0;
            LOG.info("[sp] === 纯图形类型（输入输出全空）===");
            for (Map.Entry<String, Stat> entry : stats.entrySet()) {
                Stat stat = entry.getValue();
                if (stat.total <= 0 || stat.empty != stat.total) continue;
                graphicTypes++;
                graphicRecipes += stat.total;
                LOG.info("[sp] GRAPHIC {} | 配方 {}", entry.getKey(), stat.total);
            }
            LOG.info("[sp] 纯图形类型合计 {} 个，配方 {} 条。", graphicTypes, graphicRecipes);

            LOG.info("[sp] === 带特殊条件或热量的类型 ===");
            for (Map.Entry<String, Stat> entry : stats.entrySet()) {
                Stat stat = entry.getValue();
                if (stat.condition == 0 && stat.heat == 0 && stat.special == 0) continue;
                LOG.info(
                    "[sp] COND {} | 配方 {} | 条件 {} | 热量 {} | 特殊物品 {}",
                    entry.getKey(),
                    stat.total,
                    stat.condition,
                    stat.heat,
                    stat.special);
            }
            LOG.info("[sp] 扫描完成。");
        }

        /**
         * 组样本：固定关注项 + 全量等距抽样。
         *
         * @return 样本列表。
         */
        private List<ItemStack> buildSamples() {
            List<ItemStack> samples = new ArrayList<>();
            addByName(samples, "minecraft:iron_ingot");
            addByName(samples, "gregtech:gt.metaitem.01");
            addByName(samples, "gregtech:gt.metaitem.03");
            addByName(samples, "gregtech:gt.blockmachines");
            List<ItemStack> all;
            try {
                all = ItemList.items;
            } catch (RuntimeException failure) {
                return samples;
            }
            if (all == null) return samples;
            int taken = 0;
            for (int index = 0; index < all.size() && taken < MAX_SAMPLES
                && samples.size() < MAX_SAMPLES; index += STRIDE) {
                ItemStack stack = all.get(index);
                if (stack == null || stack.getItem() == null) continue;
                samples.add(stack);
                taken++;
            }
            return samples;
        }

        /**
         * 按注册名取第一个物品作样本。
         *
         * @param samples 样本列表。
         * @param name    注册名。
         */
        private void addByName(List<ItemStack> samples, String name) {
            try {
                for (ItemStack stack : ItemList.items) {
                    if (stack == null || stack.getItem() == null) continue;
                    String id = Item.itemRegistry.getNameForObject(stack.getItem());
                    if (name.equals(id)) {
                        samples.add(stack);
                        return;
                    }
                }
            } catch (RuntimeException failure) {
                // 物品表未就绪就跳过，不影响其它样本。
            }
        }

        /**
         * 扫一个样本触发的一批处理器。
         *
         * @param handlers  处理器列表。
         * @param direction 方向标记。
         * @param stats     统计表。
         */
        private void scanOne(List<? extends IRecipeHandler> handlers, String direction, Map<String, Stat> stats) {
            if (handlers == null) return;
            for (IRecipeHandler handler : handlers) {
                if (handler == null) continue;
                String overlay = handler.getOverlayIdentifier();
                String key = direction + " | " + (overlay == null ? handler.getHandlerId() : overlay);
                int count;
                try {
                    count = handler.numRecipes();
                } catch (RuntimeException failure) {
                    continue;
                }
                if (count <= 0) continue;
                Stat stat = stats.computeIfAbsent(key, ignored -> new Stat());
                for (int index = 0; index < count; index++) {
                    stat.total++;
                    boolean empty = false;
                    try {
                        empty = handler.getIngredientStacks(index)
                            .isEmpty() && handler.getResultStack(index) == null;
                    } catch (RuntimeException ignored) {
                        // 个别处理器在无 GUI 时取槽会抛，按非空处理避免误报。
                    }
                    if (empty) stat.empty++;
                    Object recipe = gtRecipe(handler, index);
                    if (recipe == null) continue;
                    if (field(recipe, "mSpecialItems") instanceof ItemStack stack && stack.getItem() != null) {
                        stat.special++;
                    }
                    Object value = field(recipe, "mSpecialValue");
                    if (value instanceof Integer special) {
                        if (special > 0) {
                            stat.heat++;
                        } else if (special < 0) {
                            stat.condition++;
                        }
                    }
                }
            }
        }

        /**
         * 取 GT 缓存配方里的原配方对象。
         *
         * @param handler 处理器。
         * @param index   配方下标。
         * @return 原配方；不是 GT 配方返回 null。
         */
        private Object gtRecipe(IRecipeHandler handler, int index) {
            if (!(handler instanceof TemplateRecipeHandler template)) return null;
            List<?> cached;
            try {
                cached = template.arecipes;
            } catch (RuntimeException failure) {
                return null;
            }
            if (cached == null || index < 0 || index >= cached.size()) return null;
            Object entry = cached.get(index);
            if (entry == null || !CACHED_CLASS.equals(
                entry.getClass()
                    .getName())) {
                return null;
            }
            return field(entry, "mRecipe");
        }

        /**
         * 读字段。
         *
         * @param target 目标对象。
         * @param name   字段名。
         * @return 字段值；取不到返回 null。
         */
        private Object field(Object target, String name) {
            if (target == null) return null;
            try {
                Field field = target.getClass()
                    .getField(name);
                return field.get(target);
            } catch (ReflectiveOperationException | RuntimeException failure) {
                return null;
            }
        }
    }
}

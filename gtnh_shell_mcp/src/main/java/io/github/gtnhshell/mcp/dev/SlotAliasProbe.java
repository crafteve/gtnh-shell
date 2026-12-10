package io.github.gtnhshell.mcp.dev;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import codechicken.nei.ItemList;
import codechicken.nei.PositionedStack;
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
 * 开发期探针：查清「NEI 槽位」与「GT 内部配方」两层在同一个配方上的槽位对应关系，为拆通配槽做准备。
 *
 * <p>
 * 背景：NEI 的 PositionedStack 有 items[]（全部候选）与 item（仅渲染用的占位）；
 * 非 GT 配方读了 item 就丢了多选，GT 配方读 mInputs 则拿不到 GT 的 NEI handler 展开出的通配候选。
 * 若以后结构改读 NEI items[]、元数据（概率、催化剂）仍按下标从 mInputs 取，
 * 就必须先证明两层「跳过空槽」的规则一致，否则概率会静默标到错槽。
 * </p>
 *
 * <p>
 * 本类输出三组数据，行首统一前缀 [wc]：
 * 第一组：目标物品的 R/U 查询，逐配方打印 NEI 槽位（items.length、候选、chance、首个候选 stackSize）与 GT mInputs 逐项，
 * 并给出「NEI 有效槽数 vs GT 非 null 槽数」的对照；
 * 第二组：按注册表顺序等距抽 320 个物品，统计 PositionedStack.items.length 的分布（最大值、90 百分位、大于 32/100 的槽数与明细）；
 * 第三组：同一批槽上 items[0].stackSize 为 0（不消耗输入）还是 1 的计数，用于判断能否只靠 NEI 层识别催化剂。
 * </p>
 *
 * <p>
 * 本类是实验脚手架，结论写进 docs 后仍保留以便重跑，不要删。
 * 正式游戏不设置系统属性 gtnhshell.slotProbe 时本类完全不干活；重跑方式：
 * .\tool\test-pack.ps1 -World TEST -KeepUp -SlotProbe（一定要用整合包实例，dev 环境配方集不全），
 * 之后在实例的 .minecraft/logs/fml-client-latest.log 里搜 [wc]。
 * </p>
 */
@SideOnly(Side.CLIENT)
public final class SlotAliasProbe {

    /** 开关属性名，由 Gradle 的 testSlotProbe 属性写进系统属性。 */
    public static final String PROPERTY = "gtnhshell.slotProbe";

    /** 日志。 */
    private static final Logger LOG = LogManager.getLogger("gtnh_shell_mcp");

    /** GT 缓存配方类名。 */
    private static final String CACHED_CLASS = "gregtech.nei.GTNEIDefaultHandler$CachedDefaultRecipe";

    /** 每条查询里每个处理器最多打印的配方条数。 */
    private static final int MAX_RECIPES = 8;

    /** 每个槽最多打印的候选数。 */
    private static final int MAX_CANDIDATES = 3;

    /** 目标物品注册名/未本地化名关键字（GT++ 的「高算力工作站」，用户口中的工作站电路）。 */
    private static final String[] TARGET_KEYS = { "huicircuit", "hgcircuit" };

    /** 目标物品显示名关键字，中文与英文各一份。 */
    private static final String[] TARGET_NAME_KEYS = { "工作站", "hi-computation" };

    /** 最多取几个目标物品，防止名字匹配到一大堆。 */
    private static final int MAX_TARGETS = 8;

    /** 第二组要扫描的物品数。 */
    private static final int SCAN_ITEMS = 320;

    /** 单个物品在每个处理器上最多遍历的配方数。 */
    private static final int MAX_RECIPES_PER_HANDLER = 20;

    /** 单个物品最多统计的槽数，防止个别大配方把主线程拖死。 */
    private static final int MAX_SLOTS_PER_ITEM = 400;

    /** 大槽阈值。 */
    private static final int LARGE_SLOT = 32;

    /** 大槽明细的打印上限，避免刷爆日志。 */
    private static final int MAX_LARGE_PRINT = 60;

    /** 带概率数组的 GT 配方最多打印几条。 */
    private static final int MAX_CHANCED = 6;

    /** 工具类不实例化。 */
    private SlotAliasProbe() {}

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
        LOG.info("[wc] 槽位探针已注册，等物品表与世界就绪。");
    }

    /**
     * 取物品 id:meta，null 用 "null" 占位。
     *
     * @param stack 物品栈。
     * @return 可打印的 id。
     */
    private static String id(ItemStack stack) {
        if (stack == null || stack.getItem() == null) return "null";
        Object registry = Item.itemRegistry.getNameForObject(stack.getItem());
        return String.valueOf(registry) + ":" + stack.getItemDamage();
    }

    /**
     * 取物品显示名，失败用 id 兜底。
     *
     * @param stack 物品栈。
     * @return 显示名。
     */
    private static String name(ItemStack stack) {
        if (stack == null || stack.getItem() == null) return "null";
        try {
            return String.valueOf(stack.getDisplayName());
        } catch (RuntimeException failure) {
            return id(stack);
        }
    }

    /**
     * NEI 槽位的候选数。
     *
     * @param positioned NEI 槽位。
     * @return items.length；槽位或数组为空返回 0。
     */
    private static int length(PositionedStack positioned) {
        if (positioned == null || positioned.items == null) return 0;
        return positioned.items.length;
    }

    /**
     * NEI 槽位的概率。
     *
     * @param positioned NEI 槽位。
     * @return 万分比概率；取不到返回 -1。
     */
    private static int chance(PositionedStack positioned) {
        if (positioned == null) return -1;
        try {
            return positioned.getChance();
        } catch (RuntimeException failure) {
            return -1;
        }
    }

    /**
     * NEI 槽位第一个候选的 stackSize。
     *
     * @param positioned NEI 槽位。
     * @return 数量；空槽返回 -1。
     */
    private static int firstSize(PositionedStack positioned) {
        if (positioned == null || positioned.items == null || positioned.items.length == 0) return -1;
        ItemStack first = positioned.items[0];
        return first == null ? -1 : first.stackSize;
    }

    /**
     * 前几个候选的 id:meta/size。
     *
     * @param positioned NEI 槽位。
     * @return 可打印文本。
     */
    private static String candidates(PositionedStack positioned) {
        if (positioned == null || positioned.items == null || positioned.items.length == 0) return "";
        StringBuilder text = new StringBuilder();
        int shown = 0;
        for (ItemStack stack : positioned.items) {
            if (shown >= MAX_CANDIDATES) break;
            if (shown > 0) text.append(' ');
            if (stack == null || stack.getItem() == null) {
                text.append("null");
            } else {
                text.append(id(stack))
                    .append('/')
                    .append(stack.stackSize);
            }
            shown++;
        }
        return text.toString();
    }

    /**
     * 取字段值。
     *
     * @param target 目标对象。
     * @param name   字段名。
     * @return 字段值；取不到返回 null。
     */
    private static Object field(Object target, String name) {
        if (target == null) return null;
        try {
            Field field = target.getClass()
                .getField(name);
            return field.get(target);
        } catch (ReflectiveOperationException | RuntimeException failure) {
            return null;
        }
    }

    /**
     * 把反射值当物品数组用。
     *
     * @param value 反射值。
     * @return 数组；类型不符返回 null。
     */
    private static ItemStack[] stacks(Object value) {
        return value instanceof ItemStack[]array ? array : null;
    }

    /**
     * 把反射值当整数数组用。
     *
     * @param value 反射值。
     * @return 数组；类型不符返回 null。
     */
    private static int[] ints(Object value) {
        return value instanceof int[]array ? array : null;
    }

    /**
     * 整数数组的可打印文本。
     *
     * @param values 数组。
     * @return 形如 [1, 2] 的文本。
     */
    private static String intsText(int[] values) {
        StringBuilder text = new StringBuilder("[");
        for (int index = 0; index < values.length; index++) {
            if (index > 0) text.append(", ");
            text.append(values[index]);
        }
        return text.append(']')
            .toString();
    }

    /**
     * 取 GT 缓存配方对象。
     *
     * @param handler 处理器。
     * @param index   配方下标。
     * @return 缓存配方；不是 GT 的缓存配方返回 null。
     */
    private static Object cachedRecipe(IRecipeHandler handler, int index) {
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
        return entry;
    }

    /**
     * 文本是否命中任一关键字（不区分大小写）。
     *
     * @param text 文本。
     * @param keys 关键字。
     * @return 命中返回 true。
     */
    private static boolean containsAny(String text, String[] keys) {
        if (text == null) return false;
        String lower = text.toLowerCase(java.util.Locale.ROOT);
        for (String key : keys) {
            if (lower.contains(key)) return true;
        }
        return false;
    }

    /** 一次查询任务：目标物品 + 方向（R 合成、U 用途）。 */
    private static final class QueryJob {

        private final ItemStack stack;
        private final boolean crafting;

        private QueryJob(ItemStack stack, boolean crafting) {
            this.stack = stack;
            this.crafting = crafting;
        }
    }

    /** 客户端 tick 监听：世界与物品表就绪后分 tick 跑三组采集。 */
    public static final class Listener {

        /** 就绪后等多少 tick 再开始。 */
        private static final int WARMUP_TICKS = 100;

        /** 最大等待 tick，防止永久卡住。 */
        private static final int MAX_WAIT_TICKS = 20 * 60 * 10;

        private int ticks;
        private int waitTicks;
        private int phase;
        private boolean finished;

        private List<ItemStack> targets = new ArrayList<>();
        private final List<QueryJob> jobs = new ArrayList<>();
        private int jobCursor;

        private List<ItemStack> samples;
        private int sampleCursor;
        private int scannedItems;

        private final List<Integer> lengths = new ArrayList<>();
        private long slotCount;
        private long emptySlots;
        private long over32;
        private long over100;
        private long zeroCatalyst;
        private long oneCatalyst;
        private int maxLength;
        private int largePrinted;
        private int chancedDumped;
        private boolean fallbackDumped;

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
            if (++waitTicks > MAX_WAIT_TICKS) {
                LOG.warn("[wc] 等待超时，直接汇总。");
                finish();
                return;
            }
            if (phase == 0) {
                prepare();
            } else if (phase == 1) {
                stepJob();
            } else if (phase == 2) {
                stepSample();
            }
        }

        /** 找目标物品并排好第一组的查询任务。 */
        private void prepare() {
            targets = findTargets();
            LOG.info("[wc] 目标物品 {} 个：{}", targets.size(), describeTargets());
            for (ItemStack target : targets) {
                jobs.add(new QueryJob(target, true));
                jobs.add(new QueryJob(target, false));
            }
            if (jobs.isEmpty()) {
                LOG.info("[wc] 没找到工作站，改在第二组扫描里挑第一个有多候选槽的 GT 配方做对照。");
                phase = 2;
                return;
            }
            phase = 1;
        }

        /** 第一组：每 tick 跑一个查询任务。 */
        private void stepJob() {
            if (jobCursor >= jobs.size()) {
                LOG.info("[wc] 第一组完成。");
                samples = buildSamples();
                LOG.info("[wc] 第二组样本 {} 个，开始逐 tick 扫描。", samples.size());
                phase = 2;
                return;
            }
            runQuery(jobs.get(jobCursor++));
        }

        /** 第二组：每 tick 扫一个物品。 */
        private void stepSample() {
            if (samples == null) {
                samples = buildSamples();
                LOG.info("[wc] 第二组样本 {} 个，开始逐 tick 扫描。", samples.size());
                return;
            }
            if (sampleCursor >= samples.size()) {
                finish();
                return;
            }
            scanOne(samples.get(sampleCursor++));
        }

        /** 汇总并收尾。 */
        private void finish() {
            if (finished) return;
            finished = true;
            report();
        }

        /**
         * 组目标物品：按注册名、未本地化名与显示名找「高算力工作站」系列。
         *
         * @return 目标物品列表。
         */
        private List<ItemStack> findTargets() {
            List<ItemStack> found = new ArrayList<>();
            List<ItemStack> all;
            try {
                all = ItemList.items;
            } catch (RuntimeException failure) {
                return found;
            }
            if (all == null) return found;
            for (ItemStack stack : all) {
                if (stack == null || stack.getItem() == null) continue;
                String registry = id(stack);
                String localized = name(stack);
                String unlocalized = String.valueOf(stack.getUnlocalizedName());
                if (!containsAny(registry, TARGET_KEYS) && !containsAny(unlocalized, TARGET_KEYS)
                    && !containsAny(localized, TARGET_NAME_KEYS)) {
                    continue;
                }
                found.add(stack);
                if (found.size() >= MAX_TARGETS) break;
            }
            return found;
        }

        /** 目标物品的可打印描述。 */
        private String describeTargets() {
            if (targets.isEmpty()) return "（无）";
            StringBuilder text = new StringBuilder();
            for (ItemStack target : targets) {
                if (text.length() > 0) text.append(" | ");
                text.append(id(target))
                    .append('（')
                    .append(name(target))
                    .append('）');
            }
            return text.toString();
        }

        /**
         * 跑一次 R 或 U 查询并逐配方打印。
         *
         * @param job 查询任务。
         */
        private void runQuery(QueryJob job) {
            String direction = job.crafting ? "R" : "U";
            List<? extends IRecipeHandler> handlers;
            try {
                if (job.crafting) {
                    handlers = GuiCraftingRecipe.getCraftingHandlers("item", job.stack);
                } else {
                    handlers = GuiUsageRecipe.getUsageHandlers("item", job.stack);
                }
            } catch (RuntimeException failure) {
                LOG.warn("[wc] {} {} 查询失败：{}", direction, id(job.stack), String.valueOf(failure));
                return;
            }
            LOG.info("[wc] === 目标 {}（{}）{} 查询：{} 个处理器 ===", id(job.stack), name(job.stack), direction, handlers.size());
            for (IRecipeHandler handler : handlers) {
                int count;
                try {
                    count = handler.numRecipes();
                } catch (RuntimeException failure) {
                    continue;
                }
                int limit = Math.min(count, MAX_RECIPES);
                for (int index = 0; index < limit; index++) dumpRecipe(direction, handler, index);
            }
        }

        /**
         * 打印一条配方的双层数据。
         *
         * @param direction 方向标记。
         * @param handler   处理器。
         * @param index     配方下标。
         */
        private void dumpRecipe(String direction, IRecipeHandler handler, int index) {
            String recipeName;
            try {
                recipeName = handler.getRecipeName();
            } catch (RuntimeException failure) {
                recipeName = "?";
            }
            LOG.info(
                "[wc] -- {} {} #{} 类型={}",
                direction,
                handler.getClass()
                    .getName(),
                index,
                recipeName);
            List<PositionedStack> stacks;
            try {
                stacks = handler.getIngredientStacks(index);
            } catch (RuntimeException failure) {
                stacks = null;
            }
            if (stacks == null) {
                LOG.info("[wc]    NEI 输入槽读取失败");
                stacks = new ArrayList<>();
            }
            List<Integer> emptyIndexes = new ArrayList<>();
            int valid = 0;
            LOG.info("[wc]    NEI 输入槽 {} 个", stacks.size());
            for (int slot = 0; slot < stacks.size(); slot++) {
                PositionedStack positioned = stacks.get(slot);
                int len = length(positioned);
                if (len == 0) {
                    emptyIndexes.add(slot);
                } else {
                    valid++;
                }
                LOG.info(
                    "[wc]    NEI[{}] len={} chance={} size0={} cand=[{}]",
                    slot,
                    len,
                    chance(positioned),
                    firstSize(positioned),
                    candidates(positioned));
            }
            PositionedStack result;
            try {
                result = handler.getResultStack(index);
            } catch (RuntimeException failure) {
                result = null;
            }
            LOG.info("[wc]    NEI 结果 len={} chance={} cand=[{}]", length(result), chance(result), candidates(result));
            List<PositionedStack> others;
            try {
                others = handler.getOtherStacks(index);
            } catch (RuntimeException failure) {
                others = null;
            }
            if (others != null) {
                LOG.info("[wc]    NEI 其它槽 {} 个", others.size());
                for (int slot = 0; slot < others.size(); slot++) {
                    PositionedStack positioned = others.get(slot);
                    LOG.info(
                        "[wc]    NEI.other[{}] len={} chance={} cand=[{}]",
                        slot,
                        length(positioned),
                        chance(positioned),
                        candidates(positioned));
                }
            }
            dumpGt(handler, index, stacks.size(), valid, emptyIndexes, others == null ? -1 : others.size());
        }

        /**
         * 打印 GT 层并与 NEI 层对照。
         *
         * @param handler      处理器。
         * @param index        配方下标。
         * @param neiSlots     NEI 输入槽总数。
         * @param neiValid     NEI 非空输入槽数。
         * @param emptyIndexes NEI 空槽下标。
         * @param neiOthers    NEI 其它槽（非输入）数量。
         */
        private void dumpGt(IRecipeHandler handler, int index, int neiSlots, int neiValid, List<Integer> emptyIndexes,
            int neiOthers) {
            Object cached = cachedRecipe(handler, index);
            if (cached == null) {
                LOG.info("[wc]    GT 层：无（不是 GT 缓存配方）");
                return;
            }
            Object recipe = field(cached, "mRecipe");
            if (recipe == null) {
                LOG.info("[wc]    GT 层：mRecipe 为空");
                return;
            }
            ItemStack[] inputs = stacks(field(recipe, "mInputs"));
            ItemStack[] outputs = stacks(field(recipe, "mOutputs"));
            int[] inputChances = ints(field(recipe, "mInputChances"));
            int[] outputChances = ints(field(recipe, "mOutputChances"));
            int nonNull = 0;
            List<Integer> nullIndexes = new ArrayList<>();
            if (inputs != null) {
                for (int slot = 0; slot < inputs.length; slot++) {
                    ItemStack stack = inputs[slot];
                    boolean present = stack != null && stack.getItem() != null;
                    if (present) {
                        nonNull++;
                        LOG.info("[wc]    GT.mInputs[{}]={}:{}", slot, id(stack), stack.stackSize);
                    } else {
                        nullIndexes.add(slot);
                        LOG.info("[wc]    GT.mInputs[{}]=null", slot);
                    }
                }
            }
            LOG.info(
                "[wc]    GT mInputs len={} 非null={} | mOutputs len={} | mInputChances len={} | mOutputChances len={}",
                inputs == null ? -1 : inputs.length,
                nonNull,
                outputs == null ? -1 : outputs.length,
                inputChances == null ? -1 : inputChances.length,
                outputChances == null ? -1 : outputChances.length);
            if (inputChances != null) LOG.info("[wc]    GT mInputChances={}", intsText(inputChances));
            if (outputChances != null) LOG.info("[wc]    GT mOutputChances={}", intsText(outputChances));
            int nonNullOutputs = 0;
            if (outputs != null) {
                for (int slot = 0; slot < outputs.length; slot++) {
                    ItemStack stack = outputs[slot];
                    boolean present = stack != null && stack.getItem() != null;
                    if (present) nonNullOutputs++;
                    LOG.info(
                        "[wc]    GT.mOutputs[{}]={} chance={}",
                        slot,
                        present ? id(stack) + ":" + stack.stackSize : "null",
                        outputChances == null || slot >= outputChances.length ? -1 : outputChances[slot]);
                }
            }
            LOG.info(
                "[wc]    对照输出 {}：NEI 其它槽 {} vs GT mOutputs {}（非null {}）",
                neiOthers == nonNullOutputs ? "一致" : "不一致",
                neiOthers,
                outputs == null ? -1 : outputs.length,
                nonNullOutputs);
            boolean same = inputs != null && neiSlots == inputs.length && neiValid == nonNull;
            LOG.info(
                "[wc]    对照 {}：NEI 槽 {}（有效 {}） vs GT mInputs {}（非null {}）",
                same ? "一致" : "不一致",
                neiSlots,
                neiValid,
                inputs == null ? -1 : inputs.length,
                nonNull);
            if (!same) {
                LOG.info("[wc]      NEI 空槽下标={} GT null 下标={}", emptyIndexes, nullIndexes);
            }
        }

        /**
         * 遇到带概率数组的 GT 配方就细致打印一条，最多打 MAX_CHANCED 条。
         *
         * <p>
         * 概率是按下标给的，必须先看到真实的概率数组长什么样，才能判断按下标对齐会不会错位。
         * 第一组样本里概率全是满分、mInputChances 全为空，所以要单独扫出来。
         * </p>
         *
         * @param handler 处理器。
         * @param index   配方下标。
         */
        private void maybeDumpChanced(IRecipeHandler handler, int index) {
            if (chancedDumped >= MAX_CHANCED) return;
            Object cached = cachedRecipe(handler, index);
            if (cached == null) return;
            Object recipe = field(cached, "mRecipe");
            if (recipe == null) return;
            int[] inputChances = ints(field(recipe, "mInputChances"));
            int[] outputChances = ints(field(recipe, "mOutputChances"));
            if (inputChances == null && outputChances == null) return;
            chancedDumped++;
            String which = inputChances != null ? (outputChances != null ? "输入与输出都" : "只有输入") : "只有输出";
            LOG.info("[wc] === 概率配方 {}/{}：{}有概率数组 ===", chancedDumped, MAX_CHANCED, which);
            dumpRecipe("P", handler, index);
        }

        /**
         * 扫一个物品的 R 配方，累计槽位规模与催化剂统计。
         *
         * @param source 样本物品。
         */
        private void scanOne(ItemStack source) {
            scannedItems++;
            List<? extends IRecipeHandler> handlers;
            try {
                handlers = GuiCraftingRecipe.getCraftingHandlers("item", source);
            } catch (RuntimeException failure) {
                return;
            }
            int slotsForItem = 0;
            for (IRecipeHandler handler : handlers) {
                if (slotsForItem >= MAX_SLOTS_PER_ITEM) break;
                int count;
                try {
                    count = handler.numRecipes();
                } catch (RuntimeException failure) {
                    continue;
                }
                int limit = Math.min(count, MAX_RECIPES_PER_HANDLER);
                for (int index = 0; index < limit && slotsForItem < MAX_SLOTS_PER_ITEM; index++) {
                    List<PositionedStack> stacks;
                    try {
                        stacks = handler.getIngredientStacks(index);
                    } catch (RuntimeException failure) {
                        continue;
                    }
                    if (stacks == null) continue;
                    maybeDumpChanced(handler, index);
                    boolean multi = false;
                    for (int slot = 0; slot < stacks.size(); slot++) {
                        PositionedStack positioned = stacks.get(slot);
                        int len = length(positioned);
                        if (len > 1) multi = true;
                        record(len, positioned, source, slot);
                        slotsForItem++;
                    }
                    if (multi && !fallbackDumped && cachedRecipe(handler, index) != null) {
                        LOG.info("[wc] === 兜底对照：{} 名下 {} 的多候选 GT 配方 ===", id(source), name(source));
                        dumpRecipe("F", handler, index);
                        fallbackDumped = true;
                    }
                }
            }
        }

        /**
         * 记一个槽的规模与催化剂信息。
         *
         * @param len        items.length。
         * @param positioned NEI 槽位。
         * @param source     来源样本物品。
         * @param slot       槽位下标。
         */
        private void record(int len, PositionedStack positioned, ItemStack source, int slot) {
            slotCount++;
            lengths.add(len);
            if (len > maxLength) maxLength = len;
            if (len == 0) emptySlots++;
            if (len > LARGE_SLOT) over32++;
            if (len > 100) over100++;
            int size = firstSize(positioned);
            if (size == 0) {
                zeroCatalyst++;
            } else if (size == 1) {
                oneCatalyst++;
            }
            if (len > LARGE_SLOT && largePrinted < MAX_LARGE_PRINT) {
                largePrinted++;
                LOG.info(
                    "[wc] 大槽 物品={}（{}）槽={} len={} cand=[{}]",
                    id(source),
                    name(source),
                    slot,
                    len,
                    candidates(positioned));
            }
        }

        /**
         * 按注册表顺序等距抽样。
         *
         * @return 样本列表。
         */
        private List<ItemStack> buildSamples() {
            List<ItemStack> list = new ArrayList<>();
            List<ItemStack> all;
            try {
                all = ItemList.items;
            } catch (RuntimeException failure) {
                return list;
            }
            if (all == null || all.isEmpty()) return list;
            int stride = Math.max(1, all.size() / SCAN_ITEMS);
            for (int index = 0; index < all.size() && list.size() < SCAN_ITEMS; index += stride) {
                ItemStack stack = all.get(index);
                if (stack == null || stack.getItem() == null) continue;
                list.add(stack);
            }
            return list;
        }

        /** 第二组 / 第三组汇总。 */
        private void report() {
            LOG.info("[wc] === 第二组汇总 ===");
            LOG.info("[wc] 扫描物品 {} 个，统计槽 {} 个（空槽 {}）。", scannedItems, slotCount, emptySlots);
            LOG.info(
                "[wc] items.length 最大值 {}，第 90 百分位 {}，大于 {} 的槽 {} 个，大于 100 的槽 {} 个。",
                maxLength,
                percentile90(),
                LARGE_SLOT,
                over32,
                over100);
            LOG.info("[wc] 第三组催化剂：items[0].stackSize==0 的槽 {} 个，==1 的槽 {} 个。", zeroCatalyst, oneCatalyst);
            LOG.info("[wc] DONE");
        }

        /**
         * 90 百分位（最近秩法）。
         *
         * @return 第 90 百分位的 items.length。
         */
        private int percentile90() {
            if (lengths.isEmpty()) return 0;
            List<Integer> sorted = new ArrayList<>(lengths);
            sorted.sort(null);
            int index = (int) Math.ceil(sorted.size() * 0.9) - 1;
            if (index < 0) index = 0;
            if (index >= sorted.size()) index = sorted.size() - 1;
            return sorted.get(index);
        }
    }
}

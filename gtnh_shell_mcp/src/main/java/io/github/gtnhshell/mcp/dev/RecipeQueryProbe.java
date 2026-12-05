package io.github.gtnhshell.mcp.dev;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.oredict.OreDictionary;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import codechicken.nei.ItemList;
import codechicken.nei.item.ItemFluidDisplay;
import codechicken.nei.recipe.GuiCraftingRecipe;
import codechicken.nei.recipe.GuiUsageRecipe;
import codechicken.nei.recipe.ICraftingHandler;
import codechicken.nei.recipe.IRecipeHandler;
import codechicken.nei.recipe.IUsageHandler;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * 开发期实验脚手架：验证「独立单线程队列连续跑 NEI 的 R/U 查询」是否可行，并与主线程逐 tick 跑做耗时对比。
 *
 * <p>
 * 结论（2026-12-05，见 docs/草稿纸/01-NEI查询独立队列实验.md）：20 个样本各跑 R+U，
 * 主线程 sum=1859ms/max=348ms（首查冷启动），单线程队列 sum=1011ms/max=44ms，
 * 零异常、结果 SAME 20/20，队列约快 1.8 倍。正式实现按这个结论做独立查询队列，不做缓存。
 * </p>
 *
 * <p>
 * 本类保留作实验依据，未来可重跑，不要删。重跑方式：.\tool\test-km.ps1 -KeepUp -Probe，
 * 日志抓 [rq] 行。正式游戏不设置系统属性 gtnhshell.queryProbe，本类完全不干活。
 * </p>
 */
@SideOnly(Side.CLIENT)
public final class RecipeQueryProbe {

    /** 开关属性名，由 Gradle 的 testProbe 属性写进系统属性。 */
    public static final String PROPERTY = "gtnhshell.queryProbe";

    /** 日志。 */
    private static final Logger LOG = LogManager.getLogger("gtnh_shell_mcp");

    /** 每边样本数：10 物品 + 10 流体。 */
    private static final int SAMPLE_COUNT = 20;

    /** 工具类不实例化。 */
    private RecipeQueryProbe() {}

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
        LOG.info("[rq] 实验探针已注册，等物品表与世界就绪。");
    }

    /**
     * 结果签名：handler 数 + 配方总数 + 排序后的 handler id，用于两边逐样本比对。
     *
     * @param handlers 查询返回的处理器列表。
     * @return 签名。
     */
    private static String signature(List<? extends IRecipeHandler> handlers) {
        if (handlers == null) return "null";
        List<String> ids = new ArrayList<>();
        long recipes = 0;
        for (IRecipeHandler handler : handlers) {
            if (handler == null) continue;
            ids.add(handler.getHandlerId());
            recipes += handler.numRecipes();
        }
        Collections.sort(ids);
        return ids.size() + "|" + recipes + "|" + String.join(",", ids);
    }

    /** 客户端 tick 监听：先让主线程逐 tick 跑完，再让队列连续跑，最后汇总。 */
    public static final class Listener {

        /** 最大等待 tick，防止永久卡住。 */
        private static final int MAX_WAIT_TICKS = 20 * 60 * 5;

        private int ticks;
        private boolean started;
        private int mainIndex;
        private long mainFirstNanos;
        private long mainLastNanos;
        private final List<Long> mainTimes = new ArrayList<>();
        private final List<String> mainSignatures = new ArrayList<>();
        private final List<String> labels = new ArrayList<>();
        private final List<ItemStack> samples = new ArrayList<>();
        private int mainErrors;

        private ExecutorService pool;
        private final AtomicInteger poolDone = new AtomicInteger();
        private final AtomicInteger poolErrors = new AtomicInteger();
        private final AtomicLong poolSumNanos = new AtomicLong();
        private final AtomicLong poolMaxNanos = new AtomicLong();
        private final List<Long> poolTimes = Collections.synchronizedList(new ArrayList<>());
        private final String[] poolSignatures = new String[SAMPLE_COUNT];
        private long poolStartNanos;
        private long poolEndNanos;
        private boolean reported;
        private int waitTicks;

        @SubscribeEvent
        public void onClientTick(TickEvent.ClientTickEvent event) {
            if (event.phase != TickEvent.Phase.END || reported) return;
            Minecraft minecraft = Minecraft.getMinecraft();
            if (minecraft == null || minecraft.theWorld == null || !ItemList.loadFinished) return;
            ticks++;
            if (ticks < 100) return;
            waitTicks++;
            if (waitTicks > MAX_WAIT_TICKS) {
                report();
                return;
            }
            if (!started) {
                buildSamples();
                started = true;
                LOG.info("[rq] 样本 {} 个，开始主线程组。", samples.size());
                return;
            }
            if (mainIndex < samples.size()) {
                runMainStep();
                return;
            }
            if (pool == null) {
                startPool();
                return;
            }
            if (poolDone.get() >= samples.size()) report();
        }

        /** 按规则挑样本；挑不到的跳过并在日志里记一笔。 */
        private void buildSamples() {
            addSample("iron_ingot", findStack("minecraft:iron_ingot", 0, false));
            addSample("planks", findStack("minecraft:planks", 0, false));
            addSample("wool14", findStack("minecraft:wool", 14, false));
            addSample("nbt_first", findNbtStack());
            addSample("ore:plankWood", oreDictFirst("plankWood"));
            addSample("gt_machine", findIdContaining("gregtech", true));
            addSample("ae2_item", findIdContaining("appliedenergistics2", false));
            addSample("bread", new ItemStack(Items.bread));
            addSample("gunpowder", new ItemStack(Items.gunpowder));
            addFluidSamples();
            if (samples.size() < SAMPLE_COUNT) {
                LOG.warn("[rq] 只凑到 {}/{} 个样本。", samples.size(), SAMPLE_COUNT);
            }
        }

        private void addSample(String label, ItemStack stack) {
            if (stack == null) {
                LOG.warn("[rq] 样本缺失：{}", label);
                return;
            }
            if (samples.size() >= SAMPLE_COUNT) return;
            labels.add(label);
            samples.add(stack.copy());
        }

        private ItemStack findStack(String id, int meta, boolean anyMeta) {
            for (ItemStack stack : ItemList.items) {
                if (stack == null || stack.getItem() == null) continue;
                Item item = stack.getItem();
                String name = Item.itemRegistry.getNameForObject(item);
                if (name == null || !name.equals(id)) continue;
                if (!anyMeta && stack.getItemDamage() != meta) continue;
                return stack;
            }
            return null;
        }

        private ItemStack findNbtStack() {
            for (ItemStack stack : ItemList.items) {
                if (stack != null && stack.hasTagCompound()) return stack;
            }
            return null;
        }

        private ItemStack oreDictFirst(String ore) {
            List<ItemStack> stacks = OreDictionary.getOres(ore);
            return stacks.isEmpty() ? null : stacks.get(0);
        }

        private ItemStack findIdContaining(String needle, boolean block) {
            for (ItemStack stack : ItemList.items) {
                if (stack == null || stack.getItem() == null) continue;
                String name = Item.itemRegistry.getNameForObject(stack.getItem());
                if (name == null || !name.contains(needle)) continue;
                Block candidate = Block.getBlockFromItem(stack.getItem());
                boolean isBlock = candidate != null && candidate != Blocks.air
                    && Block.blockRegistry.getNameForObject(candidate) != null;
                if (block == isBlock) return stack;
            }
            return null;
        }

        private void addFluidSamples() {
            int added = 0;
            for (String name : FluidRegistry.getRegisteredFluids()
                .keySet()) {
                if (samples.size() >= SAMPLE_COUNT) break;
                Fluid fluid = FluidRegistry.getFluid(name);
                if (fluid == null) continue;
                ItemStack stack = ItemFluidDisplay.createStack(new FluidStack(fluid, 1000));
                if (stack == null) continue;
                labels.add("fluid:" + name);
                samples.add(stack);
                added++;
            }
            LOG.info("[rq] 流体样本 {} 个。", added);
        }

        /** 主线程组：一个 tick 跑一个样本的 R + U。 */
        private void runMainStep() {
            int index = mainIndex++;
            if (mainFirstNanos == 0) mainFirstNanos = System.nanoTime();
            long t0 = System.nanoTime();
            String r = guarded(() -> queryCrafting(samples.get(index)));
            long rNanos = System.nanoTime() - t0;
            long u0 = System.nanoTime();
            String u = guarded(() -> queryUsage(samples.get(index)));
            long uNanos = System.nanoTime() - u0;
            mainTimes.add(rNanos);
            mainTimes.add(uNanos);
            mainSignatures.add(r + " ## " + u);
            mainLastNanos = System.nanoTime();
            LOG.info("[rq] main {} R={}ms U={}ms", labels.get(index), rNanos / 1_000_000, uNanos / 1_000_000);
        }

        private String guarded(java.util.function.Supplier<String> action) {
            try {
                return action.get();
            } catch (Throwable error) {
                mainErrors++;
                LOG.warn("[rq] main 查询异常：{}", String.valueOf(error));
                return "ERROR:" + error.getClass()
                    .getSimpleName();
            }
        }

        /** 队列组：单线程执行器，20 个样本连续跑。 */
        private void startPool() {
            if (mainErrors > 0) {
                LOG.warn("[rq] 主线程组异常 {} 次，队列组结果可能不可比。", mainErrors);
            }
            pool = Executors.newSingleThreadExecutor(runnable -> {
                Thread thread = new Thread(runnable, "gtnhshell-recipe-probe");
                thread.setDaemon(true);
                return thread;
            });
            poolStartNanos = System.nanoTime();
            LOG.info("[rq] 主线程组结束，开始队列组。");
            for (int i = 0; i < samples.size(); i++) {
                final int index = i;
                pool.execute(() -> {
                    try {
                        long t0 = System.nanoTime();
                        String r = queryCrafting(samples.get(index));
                        long rNanos = System.nanoTime() - t0;
                        long u0 = System.nanoTime();
                        String u = queryUsage(samples.get(index));
                        long uNanos = System.nanoTime() - u0;
                        if (poolDone.getAndIncrement() == samples.size() - 1) poolEndNanos = System.nanoTime();
                        poolTimes.add(rNanos);
                        poolTimes.add(uNanos);
                        poolSumNanos.addAndGet(rNanos + uNanos);
                        poolMaxNanos.accumulateAndGet(Math.max(rNanos, uNanos), Math::max);
                        poolSignatures[index] = r + " ## " + u;
                    } catch (Throwable error) {
                        poolErrors.incrementAndGet();
                        poolSignatures[index] = "ERROR";
                        LOG.warn("[rq] pool 查询异常 {}：{}", labels.get(index), String.valueOf(error));
                        poolDone.incrementAndGet();
                    }
                });
            }
        }

        private String queryCrafting(ItemStack stack) {
            ArrayList<ICraftingHandler> handlers = GuiCraftingRecipe.getCraftingHandlers("item", stack);
            return signature(handlers);
        }

        private String queryUsage(ItemStack stack) {
            ArrayList<IUsageHandler> handlers = GuiUsageRecipe.getUsageHandlers("item", stack);
            return signature(handlers);
        }

        /** 汇总并关掉队列。 */
        private void report() {
            if (reported) return;
            reported = true;
            try {
                if (pool != null) pool.shutdownNow();
                long mainSum = 0;
                long mainMax = 0;
                for (long value : mainTimes) {
                    mainSum += value;
                    mainMax = Math.max(mainMax, value);
                }
                long poolSum = poolSumNanos.get();
                List<Long> poolCopy = new ArrayList<>(poolTimes);
                long poolMax = 0;
                long poolSumLocal = 0;
                for (long value : poolCopy) {
                    poolSumLocal += value;
                    poolMax = Math.max(poolMax, value);
                }
                LOG.info(
                    "[rq] SUMMARY main: n={} sum={}ms avg={}ms max={}ms wall={}ms errors={}",
                    mainTimes.size(),
                    mainSum / 1_000_000,
                    mainTimes.isEmpty() ? 0 : mainSum / mainTimes.size() / 1_000_000,
                    mainMax / 1_000_000,
                    (mainLastNanos - mainFirstNanos) / 1_000_000,
                    mainErrors);
                LOG.info(
                    "[rq] SUMMARY pool: n={} sum={}ms avg={}ms max={}ms wall={}ms errors={}",
                    poolCopy.size(),
                    poolSumLocal / 1_000_000,
                    poolCopy.isEmpty() ? 0 : poolSumLocal / poolCopy.size() / 1_000_000,
                    poolMax / 1_000_000,
                    (poolEndNanos - poolStartNanos) / 1_000_000,
                    poolErrors.get());
                long mainTotal = mainSum;
                long poolTotal = poolSumLocal;
                LOG.info(
                    "[rq] RATIO mainSelf={}ms poolSelf={}ms speedup={}x",
                    mainTotal / 1_000_000,
                    poolTotal / 1_000_000,
                    poolTotal == 0 ? 0 : mainTotal / poolTotal);
                int same = 0;
                for (int i = 0; i < samples.size(); i++) {
                    String a = mainSignatures.get(i);
                    String b = poolSignatures[i];
                    boolean equal = a != null && a.equals(b);
                    if (equal) same++;
                    else LOG.warn("[rq] DIFF {} main=[{}] pool=[{}]", labels.get(i), a, b);
                }
                LOG.info("[rq] SAME {}/{}", same, samples.size());
            } catch (Throwable error) {
                LOG.error("[rq] 汇总失败", error);
            }
        }
    }
}

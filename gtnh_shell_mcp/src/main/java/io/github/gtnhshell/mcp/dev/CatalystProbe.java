package io.github.gtnhshell.mcp.dev;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import codechicken.nei.ItemList;
import codechicken.nei.PositionedStack;
import codechicken.nei.recipe.GuiCraftingRecipe;
import codechicken.nei.recipe.ICraftingHandler;
import codechicken.nei.recipe.RecipeCatalysts;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * 开发期探针：打印铁锭的合成配方类型、每个类型的把手与催化剂机器命名，用于确定折叠规则。
 *
 * <p>
 * 只在设置系统属性 gtnhshell.catalystProbe 时启用；正式游戏不设置就完全不干活。
 * 实验结束本类应删除。
 * </p>
 */
@SideOnly(Side.CLIENT)
public final class CatalystProbe {

    /** 开关属性名，由 Gradle 的 testCatalyst 属性写进系统属性。 */
    public static final String PROPERTY = "gtnhshell.catalystProbe";

    /** 日志。 */
    private static final Logger LOG = LogManager.getLogger("gtnh_shell_mcp");

    /** 每个类型最多打印的机器条数。 */
    private static final int MAX_MACHINES_PER_TYPE = 8;

    /** 工具类不实例化。 */
    private CatalystProbe() {}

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
        LOG.info("[cat] 探针已注册，等物品表与世界就绪。");
    }

    /** 客户端 tick 监听：世界与物品表就绪后跑一次。 */
    public static final class Listener {

        private int ticks;
        private boolean finished;

        @SubscribeEvent
        public void onClientTick(TickEvent.ClientTickEvent event) {
            if (event.phase != TickEvent.Phase.END || finished) return;
            Minecraft minecraft = Minecraft.getMinecraft();
            if (minecraft == null || minecraft.theWorld == null || !ItemList.loadFinished) return;
            if (++ticks < 100) return;
            finished = true;
            run();
        }

        /** 跑一次查询并按类型打印。 */
        private void run() {
            long started = System.nanoTime();
            List<ICraftingHandler> handlers = GuiCraftingRecipe
                .getCraftingHandlers("item", new ItemStack(Items.iron_ingot));
            long elapsed = (System.nanoTime() - started) / 1_000_000;
            LOG.info("[cat] 铁锭 R 查询：{} 个把手，{}ms", handlers.size(), elapsed);

            Map<String, List<ICraftingHandler>> byType = new LinkedHashMap<>();
            for (ICraftingHandler handler : handlers) {
                String type = RecipeCatalysts.getRecipeID(handler);
                byType.computeIfAbsent(type, key -> new ArrayList<>())
                    .add(handler);
            }
            LOG.info("[cat] 合并后 {} 个配方类型", byType.size());

            for (Map.Entry<String, List<ICraftingHandler>> entry : byType.entrySet()) {
                String type = entry.getKey();
                List<ICraftingHandler> group = entry.getValue();
                int recipes = 0;
                for (ICraftingHandler handler : group) recipes += handler.numRecipes();
                LOG.info(
                    "[cat] TYPE {} category={} handlers={} recipes={}",
                    type,
                    group.get(0)
                        .getRecipeName(),
                    group.size(),
                    recipes);
                for (ICraftingHandler handler : group) {
                    List<PositionedStack> catalysts = RecipeCatalysts.getRecipeCatalysts(handler);
                    LOG.info(
                        "[cat]   handler {} machines={}",
                        handler.getClass()
                            .getName(),
                        catalysts.size());
                    int shown = 0;
                    for (PositionedStack catalyst : catalysts) {
                        if (shown >= MAX_MACHINES_PER_TYPE) break;
                        ItemStack stack = catalyst == null ? null : catalyst.item;
                        if (stack == null || stack.getItem() == null) continue;
                        String registry = String.valueOf(Item.itemRegistry.getNameForObject(stack.getItem()));
                        LOG.info(
                            "[cat]     machine id={} meta={} name={} unloc={}",
                            registry,
                            stack.getItemDamage(),
                            stack.getDisplayName(),
                            stack.getUnlocalizedName());
                        shown++;
                    }
                }
            }
            LOG.info("[cat] DONE");
        }
    }
}

package io.github.gtnhshell.mcp.dev;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

import net.minecraft.client.Minecraft;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import codechicken.nei.ItemList;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.gtnhshell.mcp.lookup.ItemLookup;
import io.github.gtnhshell.mcp.lookup.RecipeDirection;
import io.github.gtnhshell.mcp.lookup.RecipeLookup;

/**
 * 进游戏自动断言：直接调 ItemLookup 跑一组固定用例，日志输出 PASS/FAIL 与汇总。
 *
 * <p>
 * 与 JUnit 的分工：JUnit 测纯逻辑（分页、id 拼装、入参校验），这里测真实游戏数据
 * （物品表、显示名、矿词、流体单元）。只在设置系统属性 gtnhshell.gametest 时启用，
 * 正式游戏不设置就完全不干活。
 * </p>
 */
@SideOnly(Side.CLIENT)
public final class ResourceGameTests {

    /** 开关属性名，由 Gradle 的 testCase 属性写进系统属性。 */
    public static final String PROPERTY = "gtnhshell.gametest";

    /** 日志。 */
    private static final Logger LOG = LogManager.getLogger("gtnh_shell_mcp");

    /** 工具类不实例化。 */
    private ResourceGameTests() {}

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
        LOG.info("[gt] 游戏内断言已注册，等物品表与世界就绪。");
    }

    /** 单条用例。 */
    @FunctionalInterface
    private interface Case {

        /**
         * 执行断言。
         *
         * @throws Exception 断言失败或查询失败。
         */
        void run() throws Exception;
    }

    /** 客户端 tick 监听：世界与物品表就绪后跑一轮。 */
    public static final class Listener {

        /** 就绪后等多少 tick 再跑。 */
        private static final int WARMUP_TICKS = 100;

        private int ticks;
        private boolean finished;

        @SubscribeEvent
        public void onClientTick(TickEvent.ClientTickEvent event) {
            if (event.phase != TickEvent.Phase.END || finished) return;
            Minecraft minecraft = Minecraft.getMinecraft();
            if (minecraft == null || minecraft.theWorld == null || !ItemList.loadFinished) return;
            if (++ticks < WARMUP_TICKS) return;
            finished = true;
            runAll();
        }

        /** 跑全部用例并汇总。 */
        private void runAll() {
            int passed = 0;
            int total = 0;
            passed += check("iron_ingot", () -> {
                Map<String, Object> result = ItemLookup.find("iron_ingot", 0, 5);
                assertEquals(1, result.get("total"), "total");
                assertHasId(result, "item:minecraft:iron_ingot:0");
            });
            total++;
            passed += check("molten_stainless_steel", () -> {
                Map<String, Object> result = ItemLookup.find("molten stainless steel", 0, 10);
                assertHasId(result, "fluid:molten.stainlesssteel");
                assertAnyWithFluidField(result);
            });
            total++;
            passed += check("oredict_ingotIron", () -> {
                Map<String, Object> result = ItemLookup.find("$ingotIron", 0, 10);
                assertAtLeast(1, result.get("total"), "total");
                assertHasId(result, "item:minecraft:iron_ingot:0");
            });
            total++;
            passed += check("identifier_iron_ingot", () -> {
                Map<String, Object> result = ItemLookup.find("&minecraft:iron_ingot", 0, 5);
                assertEquals(1, result.get("total"), "total");
            });
            total++;
            passed += check("contract_id_direct", () -> {
                Map<String, Object> result = ItemLookup.find("item:minecraft:iron_ingot:0", 0, 5);
                assertEquals(1, result.get("total"), "total");
                assertHasId(result, "item:minecraft:iron_ingot:0");
            });
            total++;
            passed += check("mod_gregtech", () -> {
                Map<String, Object> result = ItemLookup.find("@gregtech", 0, 3);
                assertAtLeast(1000, result.get("total"), "total");
            });
            total++;
            passed += check("wildcard_casing", () -> {
                Map<String, Object> result = ItemLookup.find("*casing", 0, 3);
                assertAtLeast(1, result.get("total"), "total");
            });
            total++;
            passed += check("empty_query_rejected", () -> {
                try {
                    ItemLookup.find("   ", 0, 5);
                } catch (io.github.gtnhshell.mcp.protocol.ToolExecutionException expected) {
                    assertEquals("bad_query", expected.getCode(), "code");
                    return;
                }
                throw new AssertionError("empty query should be rejected");
            });
            total++;
            passed += check("offset_beyond_total", () -> {
                Map<String, Object> deep = ItemLookup.find("molten", 9999, 5);
                List<?> items = (List<?>) deep.get("items");
                if (items == null || !items.isEmpty()) throw new AssertionError("items should be empty");
                assertAtLeast(1, deep.get("total"), "total");
            });
            total++;
            passed += check("recipe_smd_diode_output", () -> {
                String diode = "item:gregtech:gt.metaitem.03:32016";
                Map<String, Object> result = RecipeLookup.find(RecipeDirection.RECIPES, diode, null, 0, 4, 30, 4, 2000);
                for (Object entry : (List<?>) result.get("groups")) {
                    if (!(entry instanceof Map<?, ?>group) || !"gt.recipe.assembler".equals(group.get("type")))
                        continue;
                    Map<?, ?> first = (Map<?, ?>) ((List<?>) group.get("previews")).get(0);
                    for (Object row : (List<?>) first.get("out")) {
                        for (Object item : (List<?>) ((Map<?, ?>) row).get("any")) {
                            if (diode.equals(((Map<?, ?>) item).get("id"))) return;
                        }
                    }
                }
                throw new AssertionError("贴片二极管预览无精确产出");
            });
            total++;
            passed += check("recipe_summary_iron", () -> {
                Map<String, Object> result = RecipeLookup
                    .find(RecipeDirection.RECIPES, "item:minecraft:iron_ingot:0", null, 0, 20, 12, 5);
                List<Object> groups = new ArrayList<>((List<?>) result.get("groups"));
                assertEquals(12, groups.size(), "groups");
                int expected = (int) result.get("groupTotal");
                while (groups.size() < expected) {
                    assertEquals(true, result.get("groupsTruncated"), "groupsTruncated");
                    assertEquals(groups.size(), result.get("nextOffset"), "nextOffset");
                    result = RecipeLookup
                        .find(RecipeDirection.RECIPES, "item:minecraft:iron_ingot:0", null, groups.size(), 20, 12, 5);
                    assertEquals(expected, result.get("groupTotal"), "groupTotal");
                    List<?> page = (List<?>) result.get("groups");
                    assertEquals(Math.min(12, expected - groups.size()), page.size(), "page size");
                    groups.addAll(page);
                }
                assertEquals(expected, groups.size(), "groupTotal");
                assertEquals(false, result.get("groupsTruncated"), "groupsTruncated");
                HashSet<Object> types = new HashSet<>();
                boolean sawBlastFurnace = false;
                for (Object entry : groups) {
                    if (!(entry instanceof Map<?, ?>group)) continue;
                    if (!types.add(group.get("type"))) throw new AssertionError("重复配方类型：" + group.get("type"));
                    if (group.containsKey("recipes") || group.containsKey("machines")) {
                        throw new AssertionError("summary must not preview recipes or machines");
                    }
                    if ("crafting".equals(group.get("type"))) {
                        assertEquals(0, group.get("machineTotal"), "crafting machineTotal");
                    }
                    if ("gt.recipe.blastfurnace".equals(group.get("type"))) {
                        List<?> recipes = (List<?>) group.get("previews");
                        if (recipes == null || recipes.isEmpty()) {
                            throw new AssertionError("blast furnace should have preview recipes");
                        }
                        Map<?, ?> first = (Map<?, ?>) recipes.get(0);
                        Map<?, ?> gt = (Map<?, ?>) first.get("gt");
                        if (gt == null || gt.get("eu") == null) {
                            throw new AssertionError("gt recipe should carry eu");
                        }
                        sawBlastFurnace = true;
                    }
                }
                if (!sawBlastFurnace) throw new AssertionError("blast furnace group missing");
            });
            total++;
            passed += check("recipe_detail_alloy", () -> {
                Map<String, Object> result = RecipeLookup.find(
                    RecipeDirection.RECIPES,
                    "item:minecraft:iron_ingot:0",
                    "gt.recipe.category.alloy_smelter_molding",
                    0,
                    20,
                    12,
                    5);
                List<?> machines = (List<?>) result.get("machines");
                boolean folded = false;
                for (Object entry : machines) {
                    if (entry instanceof Map<?, ?>machine
                        && "gt.blockmachines.basicmachine.alloysmelter".equals(machine.get("id"))) {
                        folded = true;
                    }
                }
                if (!folded) throw new AssertionError("folded alloy smelter missing: " + machines);
                assertAtLeast(1, result.get("recipeTotal"), "recipeTotal");
                if (!result.containsKey("recipesTruncated")) {
                    throw new AssertionError("recipesTruncated missing");
                }
            });
            total++;
            passed += check("usage_summary_iron", () -> {
                Map<String, Object> result = RecipeLookup
                    .find(RecipeDirection.USAGES, "item:minecraft:iron_ingot:0", null, 0, 20, 30, 5);
                List<?> groups = (List<?>) result.get("groups");
                assertAtLeast(10, groups.size(), "groups");
                boolean sawCrafting = false;
                for (Object entry : groups) {
                    if (!(entry instanceof Map<?, ?>group)) continue;
                    if (!"crafting".equals(group.get("type"))) continue;
                    sawCrafting = true;
                    List<?> recipes = (List<?>) group.get("previews");
                    if (recipes == null || recipes.isEmpty()) {
                        throw new AssertionError("crafting usage should preview recipes");
                    }
                }
                if (!sawCrafting) throw new AssertionError("crafting usage group missing");
            });
            total++;
            passed += check("usage_detail_crafting", () -> {
                Map<String, Object> result = RecipeLookup
                    .find(RecipeDirection.USAGES, "item:minecraft:iron_ingot:0", "crafting", 0, 10, 30, 5);
                assertAtLeast(1, result.get("recipeTotal"), "recipeTotal");
                List<?> recipes = (List<?>) result.get("recipes");
                if (recipes == null || recipes.isEmpty()) {
                    throw new AssertionError("locked crafting should page recipes");
                }
            });
            total++;
            LOG.info("[gt] RESULT {}/{}", passed, total);
        }

        /**
         * 跑一条用例。
         *
         * @param name 用例名。
         * @param body 断言体。
         * @return 通过返回 1，失败返回 0。
         */
        private int check(String name, Case body) {
            try {
                body.run();
                LOG.info("[gt] PASS {}", name);
                return 1;
            } catch (Throwable failure) {
                LOG.error("[gt] FAIL {}: {}", name, String.valueOf(failure));
                return 0;
            }
        }

        private static void assertEquals(Object expected, Object actual, String field) {
            if (expected == null ? actual != null : !expected.equals(actual)) {
                throw new AssertionError(field + " expected " + expected + " but was " + actual);
            }
        }

        private static void assertAtLeast(int minimum, Object actual, String field) {
            if (!(actual instanceof Number) || ((Number) actual).intValue() < minimum) {
                throw new AssertionError(field + " expected >= " + minimum + " but was " + actual);
            }
        }

        private static void assertHasId(Map<String, Object> result, String expectedId) {
            for (Object entry : (List<?>) result.get("items")) {
                if (entry instanceof Map<?, ?> && expectedId.equals(((Map<?, ?>) entry).get("id"))) return;
            }
            throw new AssertionError("missing id " + expectedId + " in " + result.get("items"));
        }

        private static void assertAnyWithFluidField(Map<String, Object> result) {
            for (Object entry : (List<?>) result.get("items")) {
                if (entry instanceof Map<?, ?> && ((Map<?, ?>) entry).get("fluid") != null) return;
            }
            throw new AssertionError("expected an item carrying a fluid field");
        }
    }
}

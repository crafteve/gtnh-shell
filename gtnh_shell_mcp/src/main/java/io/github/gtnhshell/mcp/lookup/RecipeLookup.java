package io.github.gtnhshell.mcp.lookup;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.item.ItemStack;

import codechicken.nei.ItemList;
import codechicken.nei.PositionedStack;
import codechicken.nei.recipe.GuiCraftingRecipe;
import codechicken.nei.recipe.GuiUsageRecipe;
import codechicken.nei.recipe.ICraftingHandler;
import codechicken.nei.recipe.IRecipeHandler;
import codechicken.nei.recipe.IUsageHandler;
import codechicken.nei.recipe.RecipeCatalysts;
import io.github.gtnhshell.mcp.protocol.ToolExecutionException;

/**
 * 配方与用途查询：按 NEI 的配方类型分组，机器折叠后分页返回。
 *
 * <p>
 * 没有锁定类型时只返回类型清单（粗查，默认不预览配方）；
 * 锁定类型后返回该类型的全部机器与可翻页的配方（细查）。
 * </p>
 */
public final class RecipeLookup {

    /** 分页条数默认值。 */
    public static final int DEFAULT_LIMIT = 20;

    /** 分页条数上限。 */
    public static final int MAX_LIMIT = 50;

    /** 粗查最多列出的类型数。 */
    public static final int MAX_GROUPS = 30;

    /** 粗查默认类型数：默认列全，避免玩家看到的标签页比返回的多。 */
    public static final int DEFAULT_GROUPS = MAX_GROUPS;

    /** 粗查每组预览配方上限。 */
    public static final int MAX_PER_GROUP = 10;

    /** 粗查每组默认预览条数：0 表示不预览，只给类型清单。 */
    public static final int DEFAULT_PER_GROUP = 0;

    /**
     * 有结构但对 AI 毫无价值的配方类型：铺量极大、信息密度极低。
     *
     * <p>
     * AEFacadeCrafting 是 AE2 伪装板，每个方块乘每种线缆各一条，NEI 里有两千多页；
     * tic_part_extruding 是匠魂部件压模，同理有八千多页。这两类一律不返回。
     * </p>
     */
    private static final Set<String> BLOCKED_TYPES = new HashSet<>(
        Arrays.asList("AEFacadeCrafting", "gt.recipe.category.tic_part_extruding"));

    /** 判断图形类型时每类最多抽样几条配方。 */
    private static final int GRAPHIC_PROBE = 3;

    /** 工具类不实例化。 */
    private RecipeLookup() {}

    /**
     * 执行一次查询。
     *
     * @param direction     查询方向。
     * @param rawTarget     契约 id。
     * @param type          锁定的配方类型；为空表示粗查。
     * @param offset        起始下标，仅锁定模式使用。
     * @param limit         返回条数，仅锁定模式使用。
     * @param limitGroups   粗查最多列出的类型数。
     * @param limitPerGroup 粗查每组预览条数。
     * @return 查询结果。
     * @throws ToolExecutionException 目标非法或查询失败。
     */
    public static Map<String, Object> find(RecipeDirection direction, String rawTarget, String type, int offset,
        int limit, int limitGroups, int limitPerGroup) throws ToolExecutionException {
        if (!ItemList.loadFinished) {
            throw new ToolExecutionException("not_ready", "The item list is still loading; retry shortly.");
        }
        ItemStack target = TargetResolver.resolve(rawTarget);
        List<IRecipeHandler> handlers = query(direction, target);
        if (handlers.isEmpty()) {
            Map<String, Object> empty = new LinkedHashMap<>();
            empty.put("target", rawTarget);
            empty.put("groupTotal", 0);
            empty.put("groups", new ArrayList<>());
            empty.put("groupsTruncated", false);
            return empty;
        }
        int[] skipped = new int[1];
        Map<String, List<IRecipeHandler>> groups = filterUseless(groupByType(handlers), skipped);
        String lockType = type == null ? "" : type.trim();
        Map<String, Object> out;
        if (lockType.isEmpty()) {
            out = summary(
                rawTarget,
                groups,
                clamp(limitGroups, 1, MAX_GROUPS, DEFAULT_GROUPS),
                Math.min(Math.max(limitPerGroup, 0), MAX_PER_GROUP));
        } else {
            out = detail(rawTarget, groups, lockType, Math.max(0, offset), clamp(limit, 1, MAX_LIMIT, DEFAULT_LIMIT));
        }
        if (skipped[0] > 0) out.put("skipped", skipped[0]);
        return out;
    }

    /**
     * 调 NEI 查询入口。
     *
     * @param direction 查询方向。
     * @param target    目标物品。
     * @return 处理器列表。
     */
    private static List<IRecipeHandler> query(RecipeDirection direction, ItemStack target) {
        List<IRecipeHandler> handlers = new ArrayList<>();
        if (direction == RecipeDirection.RECIPES) {
            for (ICraftingHandler handler : GuiCraftingRecipe.getCraftingHandlers("item", target)) {
                handlers.add(handler);
            }
        } else {
            for (IUsageHandler handler : GuiUsageRecipe.getUsageHandlers("item", target)) {
                handlers.add(handler);
            }
        }
        return handlers;
    }

    /**
     * 丢掉对 AI 没用的类型：铺量黑名单，以及输入输出全空的纯图形类型。
     *
     * <p>
     * 图形判定按抽样做：一个类型里只要有一条配方带输入或输出，就认为它有结构。
     * 这样不依赖维护一份易变的类型名单，GTNH 更新或者换了样本也不会漏。
     * </p>
     *
     * @param groups  按类型分好的处理器。
     * @param skipped 被丢弃的类型数（长度 1 的计数数组）。
     * @return 过滤后的分组。
     */
    private static Map<String, List<IRecipeHandler>> filterUseless(Map<String, List<IRecipeHandler>> groups,
        int[] skipped) {
        Map<String, List<IRecipeHandler>> kept = new LinkedHashMap<>();
        for (Map.Entry<String, List<IRecipeHandler>> entry : groups.entrySet()) {
            if (BLOCKED_TYPES.contains(entry.getKey()) || isGraphic(entry.getValue())) {
                skipped[0]++;
                continue;
            }
            kept.put(entry.getKey(), entry.getValue());
        }
        return kept;
    }

    /**
     * 判断一个类型是不是纯图形（抽样看有没有任何一条配方带输入或输出）。
     *
     * @param handlers 同类型的处理器。
     * @return 全是空槽位返回 true。
     */
    private static boolean isGraphic(List<IRecipeHandler> handlers) {
        int probed = 0;
        boolean sawAnyRecipe = false;
        for (IRecipeHandler handler : handlers) {
            int total;
            try {
                total = handler.numRecipes();
            } catch (RuntimeException failure) {
                continue;
            }
            for (int index = 0; index < Math.min(total, GRAPHIC_PROBE); index++) {
                sawAnyRecipe = true;
                probed++;
                Map<String, Object> recipe = RecipeCodec.encode(handler, index);
                boolean emptyIn = isEmpty(recipe.get("in"));
                boolean emptyOut = isEmpty(recipe.get("out"));
                if (!emptyIn || !emptyOut) return false;
            }
            if (probed >= GRAPHIC_PROBE) break;
        }
        return sawAnyRecipe;
    }

    /**
     * 判断列表为空或缺失。
     *
     * @param value 待判断的对象。
     * @return 为空返回 true。
     */
    private static boolean isEmpty(Object value) {
        return !(value instanceof List<?>list) || list.isEmpty();
    }

    /**
     * 按配方类型分组，保持 NEI 顺序。
     *
     * @param handlers 处理器列表。
     * @return 类型到处理器的映射。
     */
    private static Map<String, List<IRecipeHandler>> groupByType(List<IRecipeHandler> handlers) {
        Map<String, List<IRecipeHandler>> groups = new LinkedHashMap<>();
        for (IRecipeHandler handler : handlers) {
            String type = String.valueOf(RecipeCatalysts.getRecipeID(handler));
            groups.computeIfAbsent(type, key -> new ArrayList<>())
                .add(handler);
        }
        return groups;
    }

    /**
     * 粗查：默认只给类型清单（类型、分类、配方数、机器数），不预览任何配方。
     *
     * <p>
     * 摘要不是配方内容：没锁定类型时看得到「有哪几类配方、各类多少条」，
     * 看不到配方本身，也就不能据此断言「造不出来」。要判断得锁定 type 翻页看全。
     * </p>
     *
     * @param target        目标 id。
     * @param groups        分组。
     * @param limitGroups   最多类型数。
     * @param limitPerGroup 每组预览条数；0 表示不预览。
     * @return 结果。
     */
    private static Map<String, Object> summary(String target, Map<String, List<IRecipeHandler>> groups, int limitGroups,
        int limitPerGroup) {
        List<Map<String, Object>> result = new ArrayList<>();
        for (Map.Entry<String, List<IRecipeHandler>> entry : groups.entrySet()) {
            if (result.size() >= limitGroups) break;
            List<IRecipeHandler> handlers = entry.getValue();
            String type = entry.getKey();
            int recipeTotal = totalRecipes(handlers);
            Map<String, Object> group = new LinkedHashMap<>();
            group.put(
                "category",
                handlers.get(0)
                    .getRecipeName());
            group.put("type", type);
            group.put("recipeTotal", recipeTotal);
            group.put("machineTotal", foldMachines(type, handlers).size());
            if (limitPerGroup > 0) {
                List<Map<String, Object>> previews = recipesOf(handlers, 0, limitPerGroup);
                group.put("previews", previews);
                group.put("previewsShown", previews.size());
                group.put("previewsTruncated", previews.size() < recipeTotal);
            }
            result.add(group);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("target", target);
        out.put("groupTotal", groups.size());
        out.put("groups", result);
        out.put("groupsTruncated", groups.size() > limitGroups);
        return out;
    }

    /**
     * 细查：锁定一个类型，返回全部机器与分页配方。
     *
     * @param target 目标 id。
     * @param groups 分组。
     * @param type   锁定的类型。
     * @param offset 起始下标。
     * @param limit  返回条数。
     * @return 结果。
     */
    private static Map<String, Object> detail(String target, Map<String, List<IRecipeHandler>> groups, String type,
        int offset, int limit) {
        List<IRecipeHandler> handlers = groups.get(type);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("target", target);
        if (handlers == null) {
            out.put("type", type);
            out.put("machines", new ArrayList<>());
            out.put("machineTotal", 0);
            out.put("recipes", new ArrayList<>());
            out.put("recipeTotal", 0);
            out.put("offset", offset);
            out.put("recipesTruncated", false);
            return out;
        }
        List<Map<String, Object>> machines = foldMachines(type, handlers);
        int total = totalRecipes(handlers);
        int from = Math.min(offset, total);
        List<Map<String, Object>> recipes = recipesOf(handlers, from, limit);
        out.put(
            "category",
            handlers.get(0)
                .getRecipeName());
        out.put("type", type);
        out.put("machines", machines);
        out.put("machineTotal", machines.size());
        out.put("recipes", recipes);
        out.put("recipeTotal", total);
        out.put("offset", from);
        int next = from + recipes.size();
        if (next < total) out.put("nextOffset", next);
        out.put("recipesTruncated", next < total);
        return out;
    }

    /**
     * 折叠某类型的机器列表。
     *
     * @param type     类型 id。
     * @param handlers 该类型的处理器。
     * @return 机器列表。
     */
    private static List<Map<String, Object>> foldMachines(String type, List<IRecipeHandler> handlers) {
        List<PositionedStack> catalysts = RecipeCatalysts.getRecipeCatalysts(handlers.get(0));
        return MachineFolding.fold(type, catalysts);
    }

    /**
     * 跨处理器合并分页。
     *
     * @param handlers 处理器列表。
     * @param from     起始下标。
     * @param count    返回条数。
     * @return 配方列表。
     */
    private static List<Map<String, Object>> recipesOf(List<IRecipeHandler> handlers, int from, int count) {
        List<Map<String, Object>> result = new ArrayList<>();
        if (count <= 0) return result;
        int cursor = 0;
        for (IRecipeHandler handler : handlers) {
            int size = Math.max(0, handler.numRecipes());
            for (int index = 0; index < size; index++, cursor++) {
                if (cursor < from) continue;
                if (result.size() >= count) return result;
                result.add(RecipeCodec.encode(handler, index));
            }
        }
        return result;
    }

    /**
     * 统计一个类型下的配方总数。
     *
     * @param handlers 处理器列表。
     * @return 总数。
     */
    private static int totalRecipes(List<IRecipeHandler> handlers) {
        int total = 0;
        for (IRecipeHandler handler : handlers) {
            total += Math.max(0, handler.numRecipes());
        }
        return total;
    }

    /**
     * 夹取整数参数。
     *
     * @param value    原值。
     * @param min      下界。
     * @param max      上界。
     * @param fallback 缺省值。
     * @return 夹取后的值。
     */
    private static int clamp(int value, int min, int max, int fallback) {
        if (value <= 0) return fallback;
        return Math.min(max, Math.max(min, value));
    }
}

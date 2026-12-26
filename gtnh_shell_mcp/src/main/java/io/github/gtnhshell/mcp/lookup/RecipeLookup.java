package io.github.gtnhshell.mcp.lookup;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.item.ItemStack;

import com.google.gson.Gson;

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
 * 摘要按类型分页，预览额度优先覆盖不同类型；锁定类型后按配方分页，首屏附机器列表。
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

    /** NEI 可能先列出同矿词的其他产物，限制每组向前查找精确产出的成本。 */
    private static final int OUTPUT_PROBE = 16;

    /** 用紧凑 JSON 长度限制默认样本，不裁切单个配方。 */
    private static final Gson JSON = new Gson();

    /** 工具类不实例化。 */
    private RecipeLookup() {}

    /**
     * 执行一次查询。
     *
     * @param direction     查询方向。
     * @param rawTarget     契约 id。
     * @param type          锁定的配方类型；为空表示粗查。
     * @param offset        摘要的类型起点或详情的配方起点。
     * @param limit         仅限制详情配方条数，摘要按每组预览条数展示。
     * @param limitGroups   粗查最多列出的类型数。
     * @param limitPerGroup 粗查每组预览条数。
     * @return 查询结果。
     * @throws ToolExecutionException 目标非法或查询失败。
     */
    public static Map<String, Object> find(RecipeDirection direction, String rawTarget, String type, int offset,
        int limit, int limitGroups, int limitPerGroup) throws ToolExecutionException {
        // 游戏内显式预览不受工具的默认样本预算约束，详情页大小只用于锁定类型的查询。
        int pageLimit = type == null || type.isBlank() ? MAX_GROUPS * MAX_PER_GROUP : limit;
        return find(direction, rawTarget, type, offset, pageLimit, limitGroups, limitPerGroup, Integer.MAX_VALUE);
    }

    /**
     * 工具批查时每个目标独立限制样本字符数，避免首个复杂目标耗尽整批预算。详情不受此限制。
     *
     * @param direction     查询方向。
     * @param rawTarget     目标契约 id。
     * @param type          锁定的配方类型；为空时返回摘要。
     * @param offset        摘要按类型计数，详情按配方计数。
     * @param limit         摘要本页预览总额度或详情配方条数。
     * @param limitGroups   摘要每页最多返回的类型数。
     * @param limitPerGroup 每个类型最多预览的配方数。
     * @param previewChars  单目标预览数组的字符预算，不含目录。
     * @return 当前目标的摘要或详情，不修改游戏状态。
     * @throws ToolExecutionException 物品表未就绪或目标无法解析。
     */
    public static Map<String, Object> find(RecipeDirection direction, String rawTarget, String type, int offset,
        int limit, int limitGroups, int limitPerGroup, int previewChars) throws ToolExecutionException {
        if (!ItemList.loadFinished) {
            throw new ToolExecutionException("not_ready", "The item list is still loading; retry shortly.");
        }
        ItemStack target = TargetResolver.resolve(rawTarget);
        rawTarget = rawTarget.trim();
        List<IRecipeHandler> handlers = query(direction, target);
        int[] skipped = new int[1];
        Map<String, List<IRecipeHandler>> groups = filterUseless(groupByType(handlers), skipped);
        String lockType = type == null ? "" : type.trim();
        Map<String, Object> out;
        if (lockType.isEmpty()) {
            out = summary(
                rawTarget,
                groups,
                offset,
                limit,
                clamp(limitGroups, 1, MAX_GROUPS, DEFAULT_GROUPS),
                Math.min(Math.max(limitPerGroup, 0), MAX_PER_GROUP),
                previewChars);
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
     * 图形判定只检查样本，读取失败不能当作空槽。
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
            int total = handler.numRecipes();
            for (int index = 0; index < total && probed < GRAPHIC_PROBE; index++) {
                sawAnyRecipe = true;
                probed++;
                Map<String, Object> recipe = RecipeCodec.encode(handler, index);
                if (!isGraphicSample(recipe)) return false;
            }
            if (probed >= GRAPHIC_PROBE) break;
        }
        return sawAnyRecipe;
    }

    /** 只有可靠读出的空配方才支持过滤，不能把异常当成没有配方。 */
    static boolean isGraphicSample(Map<String, Object> recipe) {
        return !Boolean.TRUE.equals(recipe.get("incomplete")) && isEmpty(recipe.get("in"))
            && isEmpty(recipe.get("out"));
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
     * 轮流给本页每个类型分配预览名额，避免第一个大类挤掉其他路线。
     */
    static int[] previewCounts(int[] totals, int budget, int perGroup) {
        int[] counts = new int[totals.length];
        for (int round = 0; round < perGroup && budget > 0; round++) {
            for (int i = 0; i < totals.length && budget > 0; i++) {
                if (round >= totals[i]) continue;
                counts[i]++;
                budget--;
            }
        }
        return counts;
    }

    /**
     * 只物化额度内的配方，复用详情编码以保留输入候选、产率和机器条件。
     *
     * @param target        目标 id。
     * @param groups        分组。
     * @param offset        类型起点。
     * @param budget        该目标可展示的配方总数。
     * @param limitGroups   最多类型数。
     * @param previewChars  本页样本字符额度。
     * @param limitPerGroup 每组预览条数；0 表示不预览。
     * @return 结果。
     */
    private static Map<String, Object> summary(String target, Map<String, List<IRecipeHandler>> groups, int offset,
        int budget, int limitGroups, int limitPerGroup, int previewChars) {
        Paging page = Paging.of(groups.size(), offset, limitGroups);
        List<String> types = new ArrayList<>(groups.keySet()).subList(page.from, page.to);
        int[] totals = new int[types.size()];
        for (int i = 0; i < types.size(); i++) totals[i] = totalRecipes(groups.get(types.get(i)));
        int[] counts = previewCounts(totals, budget, limitPerGroup);
        int extraReads = OUTPUT_PROBE - 1;
        List<Map<String, Object>> result = new ArrayList<>();
        for (int i = 0; i < types.size(); i++) {
            String type = types.get(i);
            List<IRecipeHandler> handlers = groups.get(type);
            Map<String, Object> group = new LinkedHashMap<>();
            group.put(
                "category",
                handlers.get(0)
                    .getRecipeName());
            group.put("type", type);
            group.put("recipeTotal", totals[i]);
            group.put("machineTotal", foldMachines(type, handlers).size());
            List<Map<String, Object>> samples = recipesOf(handlers, 0, counts[i]);
            if (previewChars > 0 && previewChars != Integer.MAX_VALUE
                && !samples.isEmpty()
                && !produces(samples.get(0), target)) {
                int originalSize = samples.size();
                int match = firstOutput(target, Math.min(totals[i], originalSize + extraReads), index -> {
                    if (index == samples.size()) samples.addAll(recipesOf(handlers, index, 1));
                    return samples.get(index);
                });
                extraReads -= samples.size() - originalSize;
                if (match > 0) {
                    group.put("previewOffset", match);
                    previewChars = addPreviews(group, List.of(samples.get(match)), totals[i], previewChars);
                    group.put("previewLimit", "精确产出优先，查全从 type 的 offset=0 开始");
                    result.add(group);
                    continue;
                }
                samples.subList(originalSize, samples.size())
                    .clear();
            }
            previewChars = addPreviews(group, samples, totals[i], previewChars);
            result.add(group);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("target", target);
        out.put("groupTotal", groups.size());
        out.put("groups", result);
        putPage(out, page, "groupsTruncated");
        return out;
    }

    /** 首条不是目标产物时，只检查有限的后续记录；找不到不等于断供。 */
    static int firstOutput(String target, int total, java.util.function.IntFunction<Map<String, Object>> read) {
        for (int index = 1; index < Math.min(total, OUTPUT_PROBE); index++) {
            if (produces(read.apply(index), target)) return index;
        }
        return -1;
    }

    /** 同矿词可用于同一输入槽，不代表配方产出了查询的物品。 */
    private static boolean produces(Map<String, Object> recipe, String target) {
        if (Boolean.TRUE.equals(recipe.get("incomplete")) || !(recipe.get("out") instanceof List<?>outputs))
            return false;
        for (Object output : outputs) {
            if (!(output instanceof Map<?, ?>slot) || !(slot.get("any") instanceof List<?>candidates)) continue;
            for (Object candidate : candidates) {
                if (candidate instanceof Map<?, ?>item && target.equals(item.get("id"))) return true;
            }
        }
        return false;
    }

    /** 摘要与详情的偏移量单位不同，但下一页与截断标志必须一致。 */
    static void putPage(Map<String, Object> out, Paging page, String truncatedKey) {
        out.put("offset", page.from);
        if (page.nextOffset != null) out.put("nextOffset", page.nextOffset);
        out.put(truncatedKey, page.nextOffset != null);
    }

    /** 仅保留连续前缀，续查的偏移量就是已展示条数，不能跳过放不下的配方。 */
    static int addPreviews(Map<String, Object> group, List<Map<String, Object>> samples, int total, int chars) {
        int shown = 0;
        for (Map<String, Object> recipe : samples) {
            if (chars != Integer.MAX_VALUE) {
                int cost = JSON.toJson(recipe)
                    .length() + (shown == 0 ? 2 : 1);
                if (cost > chars) break;
                chars -= cost;
            }
            shown++;
        }
        if (shown > 0) group.put("previews", List.copyOf(samples.subList(0, shown)));
        if (shown < total) group.put("remaining", total - shown);
        if (shown < samples.size()) group.put("previewLimit", "按 type 续查，offset=" + shown);
        return chars;
    }

    /**
     * 细查：锁定一个类型，首屏返回全部机器，续页只给配方和机器数。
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
        List<IRecipeHandler> handlers = groups.getOrDefault(type, List.of());
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("target", target);
        List<Map<String, Object>> machines = handlers.isEmpty() ? List.of() : foldMachines(type, handlers);
        int total = totalRecipes(handlers);
        Paging page = Paging.of(total, offset, limit);
        if (!handlers.isEmpty()) out.put(
            "category",
            handlers.get(0)
                .getRecipeName());
        out.put("type", type);
        if (page.from == 0) out.put("machines", machines);
        out.put("machineTotal", machines.size());
        out.put("recipes", recipesOf(handlers, page.from, page.size()));
        out.put("recipeTotal", total);
        putPage(out, page, "recipesTruncated");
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

package io.github.gtnhshell.mcp.lookup;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.item.ItemStack;

import codechicken.nei.ItemList;
import codechicken.nei.SearchField;
import codechicken.nei.SearchTokenParser.ISearchParserProvider;
import codechicken.nei.SearchTokenParser.SearchMode;
import codechicken.nei.api.ItemFilter;
import io.github.gtnhshell.mcp.protocol.ToolExecutionException;

/**
 * 物品与流体库检索：直接借 NEI 的搜索解析器，因此玩家能搜到的语法这里都能用。
 *
 * <p>
 * 查询语法（NEI 惯例）：普通文本、通配 ? 与 *、r/正则/（扩展模式）、@模组名、$矿词、#tooltip、&标识。
 * 装了 NotEnoughCharacters 时拼音自动生效，本类不需要任何拼音代码。
 * </p>
 */
public final class ItemLookup {

    /** 单次最多返回条数。 */
    public static final int MAX_LIMIT = 50;

    /** 默认返回条数。 */
    public static final int DEFAULT_LIMIT = 20;

    /** 工具类不实例化。 */
    private ItemLookup() {}

    /**
     * 取查询词对应的过滤器。
     *
     * <p>
     * NEI 的搜索模式分 ALWAYS 与 PREFIX 两种：PREFIX 模式下前缀由解析器自己剥，
     * ALWAYS 模式下前缀字符不在 getPrefixes() 里，整串会被当普通文本——GTNH 默认就把
     * 矿词、tooltip、标识设成 ALWAYS，于是 $ # &amp; 三个前缀在游戏里其实打不出来效果。
     * 这里对 ALWAYS 前缀做一次直通：剥掉前缀，只交给该 provider，语义与玩家直觉一致。
     * </p>
     *
     * @param query 原始查询词。
     * @return 过滤器。
     */
    private static ItemFilter filterFor(String query) {
        if (query.length() > 1) {
            char first = query.charAt(0);
            String rest = query.substring(1)
                .trim();
            if (!rest.isEmpty()) {
                for (ISearchParserProvider provider : SearchField.searchParser.getProviders()) {
                    if (provider.getPrefix() == first && provider.getSearchMode() == SearchMode.ALWAYS) {
                        return provider.getFilter(rest);
                    }
                }
            }
        }
        return SearchField.searchParser.getFilter(query);
    }

    /**
     * 把查询词筛成契约 id 清单，供内核按 id 统计库存。
     *
     * <p>
     * 以 {@code item:} 或 {@code fluid:} 开头时按精确 id 处理，这样 {@code search_items} 的
     * 返回值可以直接喂进来。其余走 NEI 的搜索解析器，因此中英文名、拼音、通配、正则都能用。
     *
     * @param query 搜索词
     * @param max   最多返回多少个 id
     * @return 去重后的 id 清单
     * @throws ToolExecutionException 物品表未就绪或查询词非法
     */
       /** 匹配结果：前几个 id 加上总数，总数不受截断影响。 */
    public record Match(List<String> ids, int total) {}

    public static List<String> matchIds(String query, int max) throws ToolExecutionException {
        return match(query, max).ids();
    }

    /**
     * 把查询词筛成契约 id 清单，同时给出总数。
     *
     * <p>
     * 只带前 {@code max} 个 id 给内核数数量，总数单独带过去，这样 AI 能看到「一万多种、只带了前 200」。
     *
     * @param query 搜索词
     * @param max   最多带回多少个 id
     * @return 前几个 id 与总数
     * @throws ToolExecutionException 物品表未就绪或查询词非法
     */
    public static Match match(String query, int max) throws ToolExecutionException {
        if (query == null || query.isEmpty()) {
            throw new ToolExecutionException("bad_query", "query must be a non-empty string.");
        }
        if (query.startsWith("item:") || query.startsWith("fluid:")) {
            return new Match(List.of(query), 1);
        }
        if (!ItemList.loadFinished) {
            throw new ToolExecutionException("not_ready", "The item list is still loading; retry shortly.");
        }
        ItemFilter filter = filterFor(query);
        List<String> ids = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        int total = 0;
        for (ItemStack stack : ItemList.items) {
            if (stack == null || stack.getItem() == null) continue;
            try {
                if (!filter.matches(stack)) continue;
            } catch (RuntimeException failure) {
                // 单个物品匹配失败不影响整轮检索。
                continue;
            }
            String id = StackCodec.keyOf(stack);
            if (seen.add(id)) {
                total++;
                if (ids.size() < max) {
                    ids.add(id);
                }
            }
        }
        return new Match(List.copyOf(ids), total);
    }

    /**
     * 执行一次检索。
     *
     * <p>
     * 以 {@code item:} 或 {@code fluid:} 开头时按精确 id 直通，与 {@link #match(String, int)} 的语义一致，
     * 这样 {@code search_items} 与 {@code run_find_items} 对同一个契约 id 的识别不会分叉。
     * </p>
     *
     * @param rawQuery 搜索词或契约 id。
     * @param offset   起始下标。
     * @param limit    返回条数上限。
     * @return 分页结果。
     * @throws ToolExecutionException 物品表未就绪、查询词非法或契约 id 无法解析。
     */
    public static Map<String, Object> find(String rawQuery, int offset, int limit) throws ToolExecutionException {
        LookupRequest request = LookupRequest.parse(rawQuery, offset, limit);
        if (request.query.startsWith("item:") || request.query.startsWith("fluid:")) {
            return describeSingle(TargetResolver.resolve(request.query), request);
        }
        if (!ItemList.loadFinished) {
            throw new ToolExecutionException("not_ready", "The item list is still loading; retry shortly.");
        }
        ItemFilter filter = filterFor(request.query);
        List<ItemStack> hits = new ArrayList<>();
        for (ItemStack stack : ItemList.items) {
            if (stack == null || stack.getItem() == null) continue;
            try {
                if (filter.matches(stack)) hits.add(stack);
            } catch (RuntimeException failure) {
                // 单个物品匹配失败不影响整轮检索。
            }
        }
        hits.sort(Comparator.comparing(StackCodec::keyOf));
        List<ItemStack> unique = new ArrayList<>(hits.size());
        String lastKey = null;
        for (ItemStack stack : hits) {
            String key = StackCodec.keyOf(stack);
            if (key.equals(lastKey)) continue;
            lastKey = key;
            unique.add(stack);
        }
        Paging paging = Paging.of(unique.size(), request.offset, request.limit);
        List<Map<String, Object>> items = new ArrayList<>(paging.size());
        for (int index = paging.from; index < paging.to; index++) {
            items.add(StackCodec.describe(unique.get(index)));
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("query", request.query);
        result.put("total", unique.size());
        result.put("offset", paging.from);
        result.put("limit", request.limit);
        if (paging.nextOffset != null) result.put("nextOffset", paging.nextOffset);
        result.put("items", items);
        return result;
    }

    /**
     * 把契约 id 直通解析出的单个物品包成与普通检索一致的分页结果。
     *
     * @param stack   已解析的物品栈。
     * @param request 规范化请求。
     * @return 分页结果，total 恒为 1。
     */
    private static Map<String, Object> describeSingle(ItemStack stack, LookupRequest request) {
        Paging paging = Paging.of(1, request.offset, request.limit);
        List<Map<String, Object>> items = new ArrayList<>(paging.size());
        if (paging.size() > 0) items.add(StackCodec.describe(stack));
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("query", request.query);
        result.put("total", 1);
        result.put("offset", paging.from);
        result.put("limit", request.limit);
        if (paging.nextOffset != null) result.put("nextOffset", paging.nextOffset);
        result.put("items", items);
        return result;
    }
}

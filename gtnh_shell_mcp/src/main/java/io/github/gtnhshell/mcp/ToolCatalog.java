package io.github.gtnhshell.mcp;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeoutException;

import io.github.gtnhshell.mcp.bridge.KernelClient;
import io.github.gtnhshell.mcp.lookup.ItemLookup;
import io.github.gtnhshell.mcp.lookup.LookupQueue;
import io.github.gtnhshell.mcp.lookup.RecipeDirection;
import io.github.gtnhshell.mcp.lookup.RecipeLookup;
import io.github.gtnhshell.mcp.protocol.ToolDefinition;
import io.github.gtnhshell.mcp.protocol.ToolExecutionException;
import io.github.gtnhshell.mcp.protocol.ToolExecutor;

/**
 * 工具目录：连通性自检与物品/流体检索，配方查询随后接入。
 */
public final class ToolCatalog {

    /** 连通性自检工具名。 */
    public static final String HELLO_TOOL = "hello";

    /** 物品与流体检索工具名。 */
    public static final String FIND_RESOURCES_TOOL = "find_resources";

    /** 配方查询工具名。 */
    public static final String FIND_RECIPES_TOOL = "find_recipes";

    /** 用途查询工具名。 */
    public static final String FIND_USAGES_TOOL = "find_usages";

    /** 方块探读工具名。 */
    public static final String PROBE_BLOCK_TOOL = "probe_block";

    /** 控制台绑定表查询工具名。 */
    public static final String LIST_BINDINGS_TOOL = "list_bindings";

    /** 检索等待上限，给 MCP 层 5 秒工具超时留余量。 */
    private static final long LOOKUP_TIMEOUT_MILLIS = 4000L;

    /** 工具类不实例化。 */
    private ToolCatalog() {}

    /**
     * 取全部工具定义。
     *
     * @return 工具定义。
     */
    public static List<ToolDefinition> tools() {
        List<ToolDefinition> result = new ArrayList<>();
        result.add(
            new ToolDefinition(
                HELLO_TOOL,
                "Connectivity check. Always returns hello. Read-only.",
                schema(new LinkedHashMap<>(), Collections.emptyList())));
        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put(
            "query",
            property(
                "string",
                "NEI search text: plain text, @modname, $oredict, #tooltip, &id, wildcards ? and *, or r/regex/ in extended mode.",
                256));
        properties.put("offset", boundedInteger("Zero-based index of the first match.", 0, 1_000_000));
        properties
            .put("limit", boundedInteger("Maximum entries to return (default 20, max 50).", 1, ItemLookup.MAX_LIMIT));
        result.add(
            new ToolDefinition(
                FIND_RESOURCES_TOOL,
                "Search NEI's loaded item and fluid list. Returns contract IDs (item:<registryName>:<meta> or fluid:<name>) "
                    + "that can be fed to recipe lookups. Read-only; paginated.",
                schema(properties, Collections.singletonList("query"))));
        Map<String, Object> recipeProperties = new LinkedHashMap<>();
        recipeProperties.put(
            "target",
            property("string", "Contract id from find_resources: item:<registryName>:<meta> or fluid:<name>.", 256));
        recipeProperties
            .put("type", property("string", "Lock onto one recipe type id returned by a previous summary call.", 256));
        recipeProperties.put("offset", boundedInteger("Recipe offset, only used when type is set.", 0, 1_000_000));
        recipeProperties.put(
            "limit",
            boundedInteger(
                "Recipes per page, only used when type is set (default 20, max 50).",
                1,
                RecipeLookup.MAX_LIMIT));
        recipeProperties.put(
            "limitGroups",
            boundedInteger("Recipe types to list in summary mode (default 30, max 30).", 1, RecipeLookup.MAX_GROUPS));
        recipeProperties.put(
            "limitPerGroup",
            boundedInteger(
                "Preview recipes per type in summary mode (default 5, max 10).",
                1,
                RecipeLookup.MAX_PER_GROUP));
        result.add(
            new ToolDefinition(
                FIND_RECIPES_TOOL,
                "Query NEI crafting recipes (what this item is made from). Without type: one entry per recipe type, "
                    + "with preview machines and recipes. With type: full machine list plus a paginated recipe page. "
                    + "Read-only.",
                schema(recipeProperties, Collections.singletonList("target"))));
        result.add(
            new ToolDefinition(
                FIND_USAGES_TOOL,
                "Query NEI usages (what this item is used for). Without type: one entry per recipe type, with preview "
                    + "machines and recipes. With type: full machine list plus a paginated recipe page. Read-only.",
                schema(recipeProperties, Collections.singletonList("target"))));
        Map<String, Object> probeProperties = new LinkedHashMap<>();
        probeProperties.put("dim", boundedInteger("Dimension id.", -1, 1024));
        probeProperties.put("x", boundedInteger("Block x coordinate.", -30_000_000, 30_000_000));
        probeProperties.put("y", boundedInteger("Block y coordinate (0..255).", 0, 255));
        probeProperties.put("z", boundedInteger("Block z coordinate.", -30_000_000, 30_000_000));
        result.add(
            new ToolDefinition(
                PROBE_BLOCK_TOOL,
                "Read one block through the kernel mod: block id, storage capability, slot roles, tanks, "
                    + "GT machine semantics, ME bus markers, multiblock members. Read-only; single-player only; "
                    + "does not work while the game is paused.",
                schema(probeProperties, Arrays.asList("dim", "x", "y", "z"))));
        Map<String, Object> bindingProperties = new LinkedHashMap<>();
        bindingProperties.put("dim", boundedInteger("Dimension id.", -1, 1024));
        result.add(
            new ToolDefinition(
                LIST_BINDINGS_TOOL,
                "List loaded factory consoles and their bindings in one dimension. Read-only; single-player only.",
                schema(bindingProperties, Collections.singletonList("dim"))));
        return result;
    }

    /**
     * 取工具执行器。
     *
     * @return 工具执行器。
     */
    public static ToolExecutor executor() {
        return (name, arguments) -> {
            if (HELLO_TOOL.equals(name)) {
                return Collections.singletonMap("message", "hello");
            }
            if (FIND_RESOURCES_TOOL.equals(name)) {
                return findResources(arguments);
            }
            if (FIND_RECIPES_TOOL.equals(name)) {
                return findRecipes(RecipeDirection.RECIPES, arguments);
            }
            if (FIND_USAGES_TOOL.equals(name)) {
                return findRecipes(RecipeDirection.USAGES, arguments);
            }
            if (PROBE_BLOCK_TOOL.equals(name)) {
                return probeBlock(arguments);
            }
            if (LIST_BINDINGS_TOOL.equals(name)) {
                return listBindings(arguments);
            }
            throw new IllegalArgumentException("Unknown tool: " + name);
        };
    }

    /**
     * 执行一次物品检索，查询本身跑在独立的单线程队列上。
     *
     * @param arguments 入参。
     * @return 分页结果。
     * @throws Exception 查询失败或超时。
     */
    private static Map<String, Object> findResources(Map<String, Object> arguments) throws Exception {
        Object rawQuery = arguments.get("query");
        if (!(rawQuery instanceof String)) {
            throw new ToolExecutionException("bad_query", "query must be a string.");
        }
        String query = (String) rawQuery;
        int offset = integerArgument(arguments, "offset", 0, 0, 1_000_000);
        int limit = integerArgument(arguments, "limit", ItemLookup.DEFAULT_LIMIT, 1, ItemLookup.MAX_LIMIT);
        try {
            return LookupQueue.submit(() -> ItemLookup.find(query, offset, limit), LOOKUP_TIMEOUT_MILLIS);
        } catch (TimeoutException timeout) {
            throw new ToolExecutionException("timeout", "The lookup queue did not finish before the deadline.");
        }
    }

    /**
     * 执行一次配方查询，查询本身跑在独立的单线程队列上。
     *
     * @param arguments 入参。
     * @return 查询结果。
     * @throws Exception 查询失败或超时。
     */
    private static Map<String, Object> findRecipes(RecipeDirection direction, Map<String, Object> arguments)
        throws Exception {
        Object rawTarget = arguments.get("target");
        if (!(rawTarget instanceof String)) {
            throw new ToolExecutionException("bad_target", "target must be a string.");
        }
        String type = stringArgument(arguments, "type");
        int offset = integerArgument(arguments, "offset", 0, 0, 1_000_000);
        int limit = integerArgument(arguments, "limit", RecipeLookup.DEFAULT_LIMIT, 1, RecipeLookup.MAX_LIMIT);
        int groups = integerArgument(arguments, "limitGroups", RecipeLookup.DEFAULT_GROUPS, 1, RecipeLookup.MAX_GROUPS);
        int perGroup = integerArgument(
            arguments,
            "limitPerGroup",
            RecipeLookup.DEFAULT_PER_GROUP,
            1,
            RecipeLookup.MAX_PER_GROUP);
        try {
            return LookupQueue.submit(
                () -> RecipeLookup.find(direction, (String) rawTarget, type, offset, limit, groups, perGroup),
                LOOKUP_TIMEOUT_MILLIS);
        } catch (TimeoutException timeout) {
            throw new ToolExecutionException("timeout", "The lookup queue did not finish before the deadline.");
        }
    }

    /**
     * 取一个字符串参数。
     *
     * @param arguments 入参。
     * @param name      参数名。
     * @return 参数值；缺省或类型不对返回 null。
     */
    private static String stringArgument(Map<String, Object> arguments, String name) {
        Object value = arguments.get(name);
        return value instanceof String string ? string : null;
    }

    /**
     * 取一个整数参数。
     *
     * @param arguments 入参。
     * @param name      参数名。
     * @param fallback  缺省值。
     * @param min       最小值。
     * @param max       最大值。
     * @return 参数值。
     * @throws ToolExecutionException 类型或范围不对。
     */
    private static int integerArgument(Map<String, Object> arguments, String name, int fallback, int min, int max)
        throws ToolExecutionException {
        Object value = arguments.get(name);
        if (value == null) return fallback;
        if (!(value instanceof Number)) {
            throw new ToolExecutionException("bad_argument", name + " must be an integer.");
        }
        double number = ((Number) value).doubleValue();
        if (number != Math.rint(number) || number < min || number > max) {
            throw new ToolExecutionException("bad_argument", name + " must be between " + min + " and " + max + ".");
        }
        return (int) number;
    }

    /**
     * 构造 JSON 参数描述。
     *
     * @param type        类型。
     * @param description 说明。
     * @param maxLength   字符串最大长度，非字符串传 0。
     * @return 参数描述。
     */
    private static Map<String, Object> property(String type, String description, int maxLength) {
        Map<String, Object> property = new LinkedHashMap<>();
        property.put("type", type);
        property.put("description", description);
        if (maxLength > 0) property.put("maxLength", maxLength);
        return property;
    }

    /**
     * 构造带上下界的整数参数描述。
     *
     * @param description 说明。
     * @param min         最小值。
     * @param max         最大值。
     * @return 参数描述。
     */
    private static Map<String, Object> boundedInteger(String description, int min, int max) {
        Map<String, Object> property = property("integer", description, 0);
        property.put("minimum", min);
        property.put("maximum", max);
        return property;
    }

    /**
     * 构造对象型输入结构。
     *
     * @param properties 参数表。
     * @param required   必填参数。
     * @return 输入结构。
     */
    private static Map<String, Object> schema(Map<String, Object> properties, List<String> required) {
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        schema.put("properties", properties);
        if (!required.isEmpty()) schema.put("required", required);
        schema.put("additionalProperties", false);
        return schema;
    }

    /**
     * 经内核探读一个方块。
     *
     * <p>
     * 传输层失败抛异常；世界层失败（维度/区块未加载、坐标越界）是正常结果，原样返回。
     *
     * @param arguments 入参。
     * @return 探针结果。
     * @throws Exception 桥不可用或内核异常。
     */
    private static Map<String, Object> probeBlock(Map<String, Object> arguments) throws Exception {
        int dim = requireInt(arguments, "dim");
        int x = requireInt(arguments, "x");
        int y = requireInt(arguments, "y");
        int z = requireInt(arguments, "z");
        Map<String, Object> result = KernelClient.parse(KernelClient.probeBlock(dim, x, y, z));
        Object code = result.get("code");
        if (code instanceof String && KernelClient.isTransportCode((String) code)) {
            throw new ToolExecutionException((String) code, "kernel bridge failed: " + code);
        }
        return result;
    }

    /**
     * 经内核列出控制台与绑定。
     *
     * @param arguments 入参。
     * @return 查询结果。
     * @throws Exception 桥不可用。
     */
    private static Map<String, Object> listBindings(Map<String, Object> arguments) throws Exception {
        int dim = requireInt(arguments, "dim");
        Map<String, Object> result = KernelClient.parse(KernelClient.listBindings(dim));
        Object code = result.get("code");
        if (code instanceof String && KernelClient.isTransportCode((String) code)) {
            throw new ToolExecutionException((String) code, "kernel bridge failed: " + code);
        }
        return result;
    }

    /**
     * 读一个必需的整数参数。
     *
     * @param arguments 入参。
     * @param key       参数名。
     * @return 整数值。
     * @throws ToolExecutionException 缺失或不是整数。
     */
    private static int requireInt(Map<String, Object> arguments, String key) throws ToolExecutionException {
        Object raw = arguments.get(key);
        if (!(raw instanceof Number)) {
            throw new ToolExecutionException("bad_argument", key + " must be an integer.");
        }
        return ((Number) raw).intValue();
    }
}

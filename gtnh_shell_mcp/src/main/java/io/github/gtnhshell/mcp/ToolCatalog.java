package io.github.gtnhshell.mcp;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeoutException;

import net.minecraft.util.StatCollector;

import com.google.gson.JsonArray;
import com.google.gson.JsonPrimitive;

import io.github.gtnhshell.mcp.bridge.KernelClient;
import io.github.gtnhshell.mcp.lookup.ItemLookup;
import io.github.gtnhshell.mcp.lookup.Localizer;
import io.github.gtnhshell.mcp.lookup.LookupQueue;
import io.github.gtnhshell.mcp.lookup.RecipeDirection;
import io.github.gtnhshell.mcp.lookup.RecipeLookup;
import io.github.gtnhshell.mcp.protocol.ToolDefinition;
import io.github.gtnhshell.mcp.protocol.ToolExecutionException;
import io.github.gtnhshell.mcp.protocol.ToolExecutor;

/**
 * 工具目录：本地知识查询（find_）与需要游戏服务端执行的操作（run_、job_）。
 *
 * <p>
 * 前缀即执行域：find_ 完全不碰服务端；run_ 发起一次服务端执行，可能当场出结果，
 * 也可能变成工单；job_ 只操作已经存在的工单。
 */
public final class ToolCatalog {

    /** 连通性自检工具名。 */
    public static final String HELLO_TOOL = "hello";

    /** 物品与流体检索工具名。 */
    public static final String SEARCH_ITEMS_TOOL = "search_items";

    /** 配方查询工具名。 */
    public static final String SEARCH_RECIPES_TOOL = "search_recipes";

    /** 用途查询工具名。 */
    public static final String SEARCH_USAGES_TOOL = "search_usages";

    /** 列绑定表工具名。 */
    public static final String RUN_LIST_BINDINGS_TOOL = "run_list_bindings";

    /** 查工单工具名。 */
    public static final String JOB_STATUS_TOOL = "job_status";

    /** 取消工单工具名。 */
    public static final String JOB_CANCEL_TOOL = "job_cancel";

    /** 列工单工具名。 */
    public static final String JOB_LIST_TOOL = "job_list";

    /** 探方块工具名。 */
    public static final String RUN_PROBE_TOOL = "run_probe";

    /** 列库存工具名。 */
    public static final String RUN_LIST_ITEMS_TOOL = "run_list_items";

    /** 查找库存工具名。 */
    public static final String RUN_FIND_ITEMS_TOOL = "run_find_items";

    /** 搬运工具名。 */
    public static final String RUN_MOVE_TOOL = "run_move";

    /** 清场工具名。 */
    public static final String RUN_CLEAN_TOOL = "run_clean";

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
                SEARCH_ITEMS_TOOL,
                "Search NEI's loaded item and fluid list. Returns contract IDs (item:<registryName>:<meta> or fluid:<name>) "
                    + "that can be fed to recipe lookups. Read-only; paginated.",
                schema(properties, Collections.singletonList("query"))));
        Map<String, Object> recipeProperties = new LinkedHashMap<>();
        recipeProperties.put(
            "target",
            property("string", "Contract id from search_items: item:<registryName>:<meta> or fluid:<name>.", 256));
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
                SEARCH_RECIPES_TOOL,
                "Query NEI crafting recipes (what this item is made from). Without type: one entry per recipe type, "
                    + "with preview machines and recipes. With type: full machine list plus a paginated recipe page. "
                    + "Read-only.",
                schema(recipeProperties, Collections.singletonList("target"))));
        result.add(
            new ToolDefinition(
                SEARCH_USAGES_TOOL,
                "Query NEI usages (what this item is used for). Without type: one entry per recipe type, with preview "
                    + "machines and recipes. With type: full machine list plus a paginated recipe page. Read-only.",
                schema(recipeProperties, Collections.singletonList("target"))));
        Map<String, Object> consoleProperties = new LinkedHashMap<>();
        consoleProperties.put(
            "console",
            property(
                "string",
                "Console token (UUID), copied to the clipboard by right-clicking a factory console block.",
                64));
        result.add(
            new ToolDefinition(
                RUN_LIST_BINDINGS_TOOL,
                "List every binding of one factory console. Returns {state, console, dim, x, y, z, revision, count, "
                    + "bindings[]}. Server-authoritative read: needs the console chunk loaded, not the player nearby. "
                    + "If it does not finish within two seconds the reply is {state:'running', job} instead.",
                schema(consoleProperties, Collections.singletonList("console"))));
        Map<String, Object> jobProperties = new LinkedHashMap<>();
        jobProperties.put("console", property("string", "Console token (UUID) the job was started on.", 64));
        jobProperties
            .put("job", property("string", "Job id: the r-xxxxxxxx value returned by a run_ tool or by job_list.", 64));
        result.add(
            new ToolDefinition(
                JOB_STATUS_TOOL,
                "Read one job: {state:'queued'|'running'|'done'|'failed'|'cancelled'}. Finished results are kept for "
                    + "30 minutes. If nothing is found the reply says whether the work may already have run.",
                schema(jobProperties, java.util.Arrays.asList("console", "job"))));
        result.add(
            new ToolDefinition(
                JOB_CANCEL_TOOL,
                "Cancel one job. A job that already finished returns its final state instead.",
                schema(jobProperties, java.util.Arrays.asList("console", "job"))));
        result.add(
            new ToolDefinition(
                JOB_LIST_TOOL,
                "List the jobs of one console: still running ones plus results kept in the last 30 minutes.",
                schema(consoleProperties, Collections.singletonList("console"))));
        Map<String, Object> probeProperties = new LinkedHashMap<>();
        probeProperties.put("console", property("string", "Console token (UUID) the probe runs against.", 64));
        probeProperties.put(
            "target",
            property(
                "string",
                "Binding id from run_list_bindings. Omit it and pass dim/x/y/z to probe an arbitrary block.",
                64));
        probeProperties.put("dim", boundedInteger("Dimension id, only used when target is omitted.", -1000, 1000));
        probeProperties.put("x", boundedInteger("Block x, only used when target is omitted.", -30000000, 30000000));
        probeProperties.put("y", boundedInteger("Block y, only used when target is omitted.", -1000, 1000));
        probeProperties.put("z", boundedInteger("Block z, only used when target is omitted.", -30000000, 30000000));
        probeProperties.put("depth", property("string", "summary | standard | full. Default standard.", 16));
        result.add(
            new ToolDefinition(
                RUN_PROBE_TOOL,
                "Probe one block: structure (slot roles, limits, fluid tanks), contents, machine config and live "
                    + "state (phase, progress, current recipe, check result, shutdown). Read-only. Coverage field tells "
                    + "how much is known: gt_multiblock | gt_single | inventory | unknown.",
                schema(probeProperties, Collections.singletonList("console"))));
        Map<String, Object> listProperties = new LinkedHashMap<>();
        listProperties.put("console", property("string", "Console token (UUID) the inventory read runs against.", 64));
        listProperties.put(
            "target",
            property(
                "string",
                "all (default) | bindings | ae | a binding id. Directory view for all/bindings, detail view otherwise.",
                64));
        listProperties.put("channel", property("string", "item | fluid | all. Default all.", 8));
        listProperties.put("merge", property("boolean", "Merge same item across slots. Default true.", 0));
        listProperties.put("nbt", property("boolean", "Split entries by NBT token. Default false.", 0));
        listProperties.put("offset", boundedInteger("Entry offset, detail view only.", 0, 1_000_000));
        listProperties
            .put("limit", boundedInteger("Entries per page (default 20 directory / 50 detail, max 200).", 0, 200));
        result.add(
            new ToolDefinition(
                RUN_LIST_ITEMS_TOOL,
                "Browse what is stored. target=all|bindings returns one row per source (kind and total counts only); "
                    + "target=ae or a binding id returns that source's items and fluids with paging. Use this to look "
                    + "around; to find one specific item use run_find_items instead. Read-only.",
                schema(listProperties, Collections.singletonList("console"))));
        Map<String, Object> findProperties = new LinkedHashMap<>();
        findProperties.put("console", property("string", "Console token (UUID) the search runs against.", 64));
        findProperties.put(
            "query",
            property(
                "string",
                "NEI search text (plain, wildcards, r/regex/, @mod, $ore, #tooltip) or a contract id like "
                    + "item:minecraft:iron_ingot:0. Converted to ids locally, then counted on the server.",
                256));
        findProperties.put("target", property("string", "all (default) | bindings | ae | a binding id.", 64));
        findProperties.put("channel", property("string", "item | fluid | all. Default all.", 8));
        findProperties.put("merge", property("boolean", "Merge same item across slots. Default true.", 0));
        findProperties.put("nbt", property("boolean", "Split entries by NBT token. Default false.", 0));
        findProperties.put("offset", boundedInteger("Entry offset.", 0, 1_000_000));
        findProperties.put("limit", boundedInteger("Entries per page (default 20, max 50).", 0, 50));
        findProperties.put("sourceLimit", boundedInteger("Sources listed per item (default 10, max 50).", 0, 50));
        result.add(
            new ToolDefinition(
                RUN_FIND_ITEMS_TOOL,
                "Find where an item is and how many there are, across all bound blocks and the ME network. The "
                    + "query is matched locally (item names, @mod, $ore, r/regex/ or a contract id) and counted on the "
                    + "server. Returns matched / found / returned plus per-item sources with counts. matched is the "
                    + "total hits, only the first 200 ids are counted for stock; if matched is large, narrow the "
                    + "query. This is the default tool for 'where is X'. Read-only.",
                schema(findProperties, java.util.Arrays.asList("console", "query"))));
        Map<String, Object> moveProperties = new LinkedHashMap<>();
        moveProperties.put("console", property("string", "Console token (UUID) the move runs against.", 64));
        moveProperties.put(
            "from",
            property("string", "Source: a binding id from run_list_bindings, or ae for the ME network.", 64));
        moveProperties.put(
            "to",
            property("string", "Destination: a binding id from run_list_bindings, or ae for the ME network.", 64));
        moveProperties.put(
            "item",
            property("string", "Contract id of the thing to move: item:<registryName>:<meta> or fluid:<name>.", 256));
        moveProperties.put(
            "count",
            boundedInteger(
                "How many to move: items in pieces, fluids in mB. Required. This is a wish, not a promise.",
                1,
                Integer.MAX_VALUE));
        moveProperties.put(
            "nbt",
            property(
                "string",
                "NBT token from run_list_items or run_find_items with nbt=true. Omit to move any NBT variant.",
                32));
        moveProperties.put("fromSlot", property("string", "Optional source position key, e.g. 3 or h1:3.", 32));
        moveProperties.put("toSlot", property("string", "Optional destination position key, e.g. 5 or h1:3.", 32));
        moveProperties.put(
            "fromHatch",
            property("string", "Fluid only: source hatch key h1, h2... as shown by run_probe. Omit to auto-pick.", 32));
        moveProperties.put(
            "toHatch",
            property(
                "string",
                "Fluid only: destination hatch key h1, h2... as shown by run_probe. Omit to auto-pick.",
                32));
        moveProperties.put("steps", boundedInteger("Per-step rows to return (default 20, 0 = none, max 200).", 0, 200));
        result.add(
            new ToolDefinition(
                RUN_MOVE_TOOL,
                "Move one kind of item or fluid between a bound block and/or the ME network. Runs in a single tick "
                    + "and may move part of the steps: on failure check moved/sourceLeft before retrying. Before "
                    + "moving, check the destination with run_list_items and make sure it is empty. Find ids first "
                    + "with run_find_items. Gets past faces, covers and input limits on purpose, so a successful move "
                    + "does NOT mean the machine will use the item - check with run_probe if unsure.",
                schema(moveProperties, java.util.Arrays.asList("console", "from", "to", "item", "count"))));
        Map<String, Object> cleanProperties = new LinkedHashMap<>();
        cleanProperties.put(
            "console",
            property("string", "Console token. Get it from the console block or the binding wand.", 64));
        cleanProperties.put(
            "from",
            property(
                "string",
                "Binding id of the source GT machine. Must be a single-block machine or a formed multiblock "
                    + "controller; plain containers are rejected.",
                64));
        cleanProperties.put(
            "to",
            property(
                "string",
                "Optional destination: ae or a bound container id. Omit to use the ME network first, then bound "
                    + "containers in binding order. A machine is never accepted as a destination.",
                64));
        cleanProperties.put("scope", property("string", "What to clear: items, fluids, or both (default both).", 16));
        cleanProperties.put(
            "kindsLimit",
            boundedInteger("Maximum distinct content kinds accepted (kernel default 200).", 0, Integer.MAX_VALUE));
        cleanProperties
            .put("maxItem", boundedInteger("Per-kind item limit (kernel default 10000).", 0, Integer.MAX_VALUE));
        cleanProperties.put(
            "maxFluid",
            boundedInteger("Per-kind fluid limit in mB (kernel default 10000).", 0, Integer.MAX_VALUE));
        cleanProperties
            .put("steps", boundedInteger("Per-step rows to return (default 20, 0 = none, max 200).", 0, 200));
        result.add(
            new ToolDefinition(
                RUN_CLEAN_TOOL,
                "Workspace cleanup before preparing a GT machine: clear its input/output slots and tanks to the "
                    + "ME network or a bound container so the workspace is empty for the next job. This is NOT for "
                    + "collecting products - use run_move for that. Refuses while the machine is running. Auto-refilling hatches such as the water reservoir are skipped and reported. Runs "
                    + "across ticks: if it takes longer than two seconds the call returns running with a job id; poll "
                    + "job_status. Stops at the first failure and does NOT roll back what already moved - read steps "
                    + "before retrying. Cancelling returns only cancelled, so inspect the machine before retrying.",
                schema(cleanProperties, java.util.Arrays.asList("console", "from"))));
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
            if (SEARCH_ITEMS_TOOL.equals(name)) {
                return findResources(arguments);
            }
            if (SEARCH_RECIPES_TOOL.equals(name)) {
                return findRecipes(RecipeDirection.RECIPES, arguments);
            }
            if (SEARCH_USAGES_TOOL.equals(name)) {
                return findRecipes(RecipeDirection.USAGES, arguments);
            }
            if (RUN_LIST_BINDINGS_TOOL.equals(name)) {
                return bridgeResult(KernelClient.listBindings(requireString(arguments, "console")));
            }
            if (JOB_STATUS_TOOL.equals(name)) {
                return bridgeResult(
                    KernelClient.jobStatus(requireString(arguments, "console"), requireString(arguments, "job")));
            }
            if (JOB_CANCEL_TOOL.equals(name)) {
                return bridgeResult(
                    KernelClient.jobCancel(requireString(arguments, "console"), requireString(arguments, "job")));
            }
            if (JOB_LIST_TOOL.equals(name)) {
                return bridgeResult(KernelClient.jobList(requireString(arguments, "console")));
            }
            if (RUN_PROBE_TOOL.equals(name)) {
                return probe(arguments);
            }
            if (RUN_MOVE_TOOL.equals(name)) {
                return bridgeResult(
                    KernelClient.move(
                        requireString(arguments, "console"),
                        requireString(arguments, "from"),
                        requireString(arguments, "to"),
                        requireString(arguments, "item"),
                        integerArgument(arguments, "count", 0, 1, Integer.MAX_VALUE),
                        stringArgument(arguments, "nbt"),
                        stringArgument(arguments, "fromSlot"),
                        stringArgument(arguments, "toSlot"),
                        stringArgument(arguments, "fromHatch"),
                        stringArgument(arguments, "toHatch"),
                        integerArgument(arguments, "steps", 20, 0, 200)));
            }
            if (RUN_CLEAN_TOOL.equals(name)) {
                return bridgeResult(
                    KernelClient.clean(
                        requireString(arguments, "console"),
                        requireString(arguments, "from"),
                        stringArgument(arguments, "to"),
                        stringArgument(arguments, "scope"),
                        integerArgument(arguments, "kindsLimit", 0, 0, Integer.MAX_VALUE),
                        integerArgument(arguments, "maxItem", 0, 0, Integer.MAX_VALUE),
                        integerArgument(arguments, "maxFluid", 0, 0, Integer.MAX_VALUE),
                        integerArgument(arguments, "steps", 20, 0, 200)));
            }
            if (RUN_FIND_ITEMS_TOOL.equals(name)) {
                return findItems(arguments);
            }
            if (RUN_LIST_ITEMS_TOOL.equals(name)) {
                return bridgeResult(
                    KernelClient.listItems(
                        requireString(arguments, "console"),
                        stringArgument(arguments, "target"),
                        stringArgument(arguments, "channel"),
                        booleanArgument(arguments, "merge", true),
                        booleanArgument(arguments, "nbt", false),
                        integerArgument(arguments, "offset", 0, 0, 1_000_000),
                        integerArgument(arguments, "limit", 0, 0, 200)));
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
     * @param direction 查询方向。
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
     * 在库存里找东西：先在本地把查询词筛成 id，再让核芯按 id 统计。
     *
     * <p>
     * 匹配留在桥里是因为服务端只有一种语言，专用服固定英文；用中文搜在服务端会静默零结果。
     * 内核只认契约 id，不做任何字符串比较。
     *
     * @param arguments 入参
     * @return 结果表
     * @throws ToolExecutionException 参数不合法、本地检索失败或传输层失败
     */
    private static Map<String, Object> findItems(Map<String, Object> arguments) throws ToolExecutionException {
        String console = requireString(arguments, "console");
        String query = requireString(arguments, "query");
        String target = stringArgument(arguments, "target");
        String channel = stringArgument(arguments, "channel");
        boolean merge = booleanArgument(arguments, "merge", true);
        boolean nbt = booleanArgument(arguments, "nbt", false);
        int offset = integerArgument(arguments, "offset", 0, 0, 1_000_000);
        int limit = integerArgument(arguments, "limit", 0, 0, 50);
        int sourceLimit = integerArgument(arguments, "sourceLimit", 0, 0, 50);
        ItemLookup.Match matchedIds;
        try {
            matchedIds = LookupQueue.submit(() -> ItemLookup.match(query, 200), LOOKUP_TIMEOUT_MILLIS);
        } catch (TimeoutException timeout) {
            throw new ToolExecutionException("timeout", "The lookup queue did not finish before the deadline.");
        } catch (ToolExecutionException expected) {
            throw expected;
        } catch (Exception other) {
            throw new ToolExecutionException("lookup_failed", "The local item lookup failed.");
        }
        List<String> ids = matchedIds.ids();
        int total = matchedIds.total();
        if (ids.isEmpty()) {
            Map<String, Object> empty = new LinkedHashMap<>();
            empty.put("query", query);
            empty.put("matched", 0);
            empty.put("found", 0);
            empty.put("returned", 0);
            empty.put("items", Collections.emptyList());
            return empty;
        }
        JsonArray array = new JsonArray();
        for (String id : ids) {
            array.add(new JsonPrimitive(id));
        }
        return bridgeResult(
            KernelClient.findItems(
                console,
                query,
                total,
                array.toString(),
                target,
                channel,
                merge,
                nbt,
                offset,
                limit,
                sourceLimit));
    }

    /**
     * 执行一次方块探测。
     *
     * @param arguments 入参
     * @return 探测结果
     * @throws ToolExecutionException 参数不合法或传输层失败
     */
    private static Map<String, Object> probe(Map<String, Object> arguments) throws ToolExecutionException {
        String console = requireString(arguments, "console");
        String target = stringArgument(arguments, "target");
        int dim = integerArgument(arguments, "dim", 0, -1000, 1000);
        int x = integerArgument(arguments, "x", 0, -30000000, 30000000);
        int y = integerArgument(arguments, "y", 0, -1000, 1000);
        int z = integerArgument(arguments, "z", 0, -30000000, 30000000);
        String depth = stringArgument(arguments, "depth");
        return bridgeResult(
            KernelClient
                .probe(console, target == null ? "" : target, dim, x, y, z, depth == null ? "standard" : depth));
    }

    /**
     * 解析内核回执：传输层失败抛异常，世界层结果原样返回。
     *
     * @param json 内核返回的 JSON 文本。
     * @return 结果表。
     * @throws ToolExecutionException 传输层失败。
     */
    private static Map<String, Object> bridgeResult(String json) throws ToolExecutionException {
        Map<String, Object> result = KernelClient.parse(json);
        Object code = result.get("code");
        if (code instanceof String && KernelClient.isTransportCode((String) code)) {
            throw new ToolExecutionException((String) code, "kernel bridge failed: " + code);
        }
        // 内核按服务端语言给名字，这里按 nameKey 重翻成本地语言；翻不出来保留原名。
        return Localizer.apply(result, StatCollector::translateToLocal);
    }

    /**
     * 取一个必需的字符串参数。
     *
     * @param arguments 入参。
     * @param name      参数名。
     * @return 参数值。
     * @throws ToolExecutionException 缺失、为空或类型不对。
     */
    private static String requireString(Map<String, Object> arguments, String name) throws ToolExecutionException {
        Object value = arguments.get(name);
        if (!(value instanceof String text) || text.isEmpty()) {
            throw new ToolExecutionException("bad_argument", name + " must be a non-empty string.");
        }
        return text;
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
     * 取一个布尔参数。
     *
     * @param arguments 入参
     * @param name      参数名
     * @param fallback  缺省值
     * @return 参数值
     */
    private static boolean booleanArgument(Map<String, Object> arguments, String name, boolean fallback) {
        Object value = arguments.get(name);
        return value instanceof Boolean flag ? flag : fallback;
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
}

package io.github.gtnhshell.mcp;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeoutException;

import net.minecraft.util.StatCollector;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.google.gson.JsonArray;
import com.google.gson.JsonPrimitive;

import io.github.gtnhshell.mcp.bridge.KernelClient;
import io.github.gtnhshell.mcp.bridge.MoveColors;
import io.github.gtnhshell.mcp.lookup.ItemLookup;
import io.github.gtnhshell.mcp.lookup.Localizer;
import io.github.gtnhshell.mcp.lookup.LookupQueue;
import io.github.gtnhshell.mcp.lookup.RecipeDirection;
import io.github.gtnhshell.mcp.lookup.RecipeLookup;
import io.github.gtnhshell.mcp.protocol.ToolDefinition;
import io.github.gtnhshell.mcp.protocol.ToolExecutionException;
import io.github.gtnhshell.mcp.protocol.ToolExecutor;

/**
 * 工具目录：本地知识查询（search_）与需要游戏服务端执行的操作（run_、job_）。
 *
 * <p>
 * 前缀即执行域：search_ 完全不碰服务端；run_ 发起一次服务端执行，可能当场出结果，
 * 也可能变成工单；job_ 只操作已经存在的工单。
 */
public final class ToolCatalog {

    /** 日志。 */
    private static final Logger LOG = LogManager.getLogger("gtnh_shell_mcp");

    /** 连通性自检工具名。 */
    public static final String HELLO_TOOL = "hello";

    /** 物品与流体检索工具名。 */
    public static final String SEARCH_ITEMS_TOOL = "search_items";

    /** 配方查询工具名。 */
    public static final String SEARCH_RECIPES_TOOL = "search_recipes";

    /** 用途查询工具名。 */
    public static final String SEARCH_USAGES_TOOL = "search_usages";

    /** 合成和用途共用查询规则，不共用断供判断。 */
    private static final String LOOKUP_DESCRIPTION = "只读，逐目标看 results 或其中的 error。摘要按类型分页；remaining 是未展示条数。补查传 type，有 previewOffset 从 offset=0 查全，否则 offset=已展示条数。"
        + "两种分页都把 nextOffset 传回 offset；详情末页 recipesTruncated=false。需核对机器时从 type 详情 offset=0 开始，只有该页带 machines，machinesFrom 引用同批目标 id；用 run_list_bindings 和 run_probe 核实。"
        + "输入每槽 any 任选其一，顺序非优先级；anyTotal 表示截断前总数。n 默认1件，流体按mB，p 为百分比。catalyst: true 是不消耗输入（如模具），一般仍需在场；routingCircuit: true 是 GT 编程电路的选路槽（非消耗，只是电路号条件，不是真实材料），不要按普通原料备料；若 run_probe 的 virtualCircuit 显示机器支持虚拟槽，用 run_set_circuit 设电路号即可，无需合成或搬运真实选路电路。数量大于 0 的电路板或其它真实消耗件不会标 routingCircuit，仍要按库存核对。"
        + "核对 gt.eu（EU/t）、amp、ticks、condition 和 specialItem。incomplete 表示读取不全，不能比价或排除路线。";

    /** 只有合成查询能用来判断原料断供。 */
    private static final String RECIPE_DESCRIPTION = "默认 previews 只给样本，不是最优排序。核对 out 的实际 id，NEI 可能混入其他产物。先用 run_find_items 批查库存，只展开缺口。"
        + "已有可行路线也要比较上游允许的普通件、贴片件等。复用已查全的配方，只查未知候选（一个用 target，多个用 targets）。按等量成品和整批次数比较原料消耗；同名不等于可替换。"
        + "任一必需槽的全部候选均不可行才可据此排除该配方；候选截断、遗漏类型或配方时不能断言断供。"
        + LOOKUP_DESCRIPTION;

    /** 默认样本按目标均分，给每个候选留出比较机会。 */
    private static final int BATCH_PREVIEWS = 16;

    /** 单目标不占满批次额度，避免简单查找返回整本配方。 */
    private static final int TARGET_PREVIEWS = 4;

    /** 默认只限制样本 JSON 字符数，目录、错误和续查信息不计入。 */
    private static final int BATCH_PREVIEW_CHARS = 6_000;

    /** 配方批量查询最多几个目标。 */
    private static final int MAX_TARGETS = 16;

    /** 库存批量查询最多几个查询词。 */
    private static final int MAX_QUERIES = 32;

    /** 内核一次最多接受多少个 id。 */
    private static final int KERNEL_MAX_IDS = 200;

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

    /** 配电路工具名。 */
    public static final String RUN_SET_CIRCUIT_TOOL = "run_set_circuit";

    /** 值守收产物工具名。 */
    public static final String RUN_COLLECT_TOOL = "run_collect";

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
                "连通性检查，总是返回 hello。只读。",
                schema(new LinkedHashMap<>(), Collections.emptyList())));
        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("query", property("string", "NEI 搜索词：普通文本、@模组名、$矿词、#tooltip、&id、通配符 ? 与 *，扩展模式下可写 r/正则/。", 256));
        properties.put("offset", boundedInteger("从第几条开始，0 起。", 0, 1_000_000));
        properties.put("limit", boundedInteger("最多返回多少条（默认 20，上限 50）。", 1, ItemLookup.MAX_LIMIT));
        result.add(
            new ToolDefinition(
                SEARCH_ITEMS_TOOL,
                "搜索 NEI 已加载的物品与流体。返回契约 id（item:<注册名>:<meta> 或 fluid:<名字>），可喂给配方查询。也可直接传契约 id 做精确匹配；批量核对多个原料请用 run_find_items 的 queries（最多 32 个）。只读，分页。",
                schema(properties, Collections.singletonList("query"))));
        Map<String, Object> recipeProperties = new LinkedHashMap<>();
        recipeProperties.put("target", property("string", "单个契约 id，例 item:minecraft:iron_ingot:0；与 targets 二选一。", 256));
        recipeProperties
            .put("targets", stringArray("一次查多个目标的契约 id 数组，与 target 二选一，最多 16 个；批量核对多个候选原料比逐个查快", MAX_TARGETS));
        recipeProperties.put("type", property("string", "传摘要中的 type 看详情，例 crafting；批查时所有目标共用。", 256));
        recipeProperties.put("offset", boundedInteger("从0起，摘要按类型、详情按配方；换类型重置。", 0, 1_000_000));
        recipeProperties.put("limit", boundedInteger("每页配方数，仅在给了 type 时使用（默认 20，上限 50）。", 1, RecipeLookup.MAX_LIMIT));
        recipeProperties.put(
            "limitGroups",
            boundedInteger("摘要每页类型数，默认30；groupsTruncated 时用 nextOffset 续查。", 1, RecipeLookup.MAX_GROUPS));
        recipeProperties.put(
            "limitPerGroup",
            boundedInteger("摘要每类预览数：省略时合成限量比较、用途仅目录；0 只看目录，1–10 显式展开，批查慎用。", 0, RecipeLookup.MAX_PER_GROUP));
        result.add(
            new ToolDefinition(
                SEARCH_RECIPES_TOOL,
                "查 NEI 合成配方（这个物品由什么做出来）。" + RECIPE_DESCRIPTION,
                schema(recipeProperties, Collections.emptyList())));
        result.add(
            new ToolDefinition(
                SEARCH_USAGES_TOOL,
                "查 NEI 用途（这个物品用来做什么）。" + LOOKUP_DESCRIPTION,
                schema(recipeProperties, Collections.emptyList())));
        Map<String, Object> consoleProperties = new LinkedHashMap<>();
        consoleProperties.put("console", property("string", "控制台令牌（UUID），右键工厂控制台方块可复制到剪贴板。", 64));
        result.add(
            new ToolDefinition(
                RUN_LIST_BINDINGS_TOOL,
                "列出某个工厂控制台的全部绑定。返回 {state, console, dim, x, y, z, revision, count, bindings[]}。bindings[] 每项带 name / displayName / machineType / multiblock / mode / recipeMap / tier / energyHatchTiers：name 是按当前类型、结构、序号和配方供电能力现算的显示名（单方块如 卷板机-1-HV，多方块如 多方块-卷板机-1-HV），不是可寻址的地址；displayName 保留 GT 原始本地化名；tier 是有效配方供电档位（不是简单平均或原始仓级，如双 HV 大化反为 EV），energyHatchTiers 是原始能源输入仓档位数组（双 HV 为 [HV,HV]）；mode 是当前 machineMode 数字字符串（无模式切换为 null），recipeMap 是配方表原值。unknown 不能当成满足要求。服务端权威读取：需要控制台所在区块加载，不需要玩家在旁边。两秒内没完成会回 {state:'running', job}。",
                schema(consoleProperties, Collections.singletonList("console"))));
        Map<String, Object> jobProperties = new LinkedHashMap<>();
        jobProperties.put("console", property("string", "发起该工单的控制台令牌（UUID）。", 64));
        jobProperties.put("job", property("string", "工单号：run_ 工具或 job_list 返回的 r-xxxxxxxx。", 64));
        result.add(
            new ToolDefinition(
                JOB_STATUS_TOOL,
                "查一张工单：{state:'queued'|'running'|'done'|'failed'|'cancelled'}。完成结果保留 30 分钟。查不到时会说明动作可能已经执行过。",
                schema(jobProperties, java.util.Arrays.asList("console", "job"))));
        result.add(
            new ToolDefinition(
                JOB_CANCEL_TOOL,
                "取消一张工单。已经结束的工单会返回它的终态。",
                schema(jobProperties, java.util.Arrays.asList("console", "job")),
                false));
        result.add(
            new ToolDefinition(
                JOB_LIST_TOOL,
                "列出一个控制台的工单：还在跑的，加上最近 30 分钟的结果。",
                schema(consoleProperties, Collections.singletonList("console"))));
        Map<String, Object> probeProperties = new LinkedHashMap<>();
        probeProperties.put("console", property("string", "探测所用的控制台令牌（UUID）。", 64));
        probeProperties.put("target", property("string", "run_list_bindings 给的绑定 id。省略时改用 dim/x/y/z 探测任意方块。", 64));
        probeProperties.put("dim", boundedInteger("维度 id，仅在省略 target 时使用。", -1000, 1000));
        probeProperties.put("x", boundedInteger("方块 x，仅在省略 target 时使用。", -30000000, 30000000));
        probeProperties.put("y", boundedInteger("方块 y，仅在省略 target 时使用。", -1000, 1000));
        probeProperties.put("z", boundedInteger("方块 z，仅在省略 target 时使用。", -30000000, 30000000));
        probeProperties.put(
            "depth",
            property(
                "string",
                "summary | standard | full，默认 standard；summary 只给统计；standard 给全部字段；full 目前与 standard 输出相同，保留给将来的排错字段，尚无可用的额外内容。",
                64));
        result.add(
            new ToolDefinition(
                RUN_PROBE_TOOL,
                "探测一个方块：结构（槽位角色、上限、流体罐）、内容、机器配置与运行状态（阶段、进度、当前配方、检查结果、停机原因）。只读。输出字段：target / block / coverage / tier / facing / owner / slots / contents / emptySlots / energy / config / state。"
                    + "机器身份：target 是机器项时带 name / displayName / machineType / multiblock / mode / recipeMap / tier / energyHatchTiers；name 是按当前配方表、结构、序号和有效供电能力现算的显示名（单方块如 卷板机-1-HV，多方块如 多方块-卷板机-1-HV），不是地址，桥不会再按旧翻译键改它；displayName 是 GT 原始本地化名。"
                    + "machineType 是配方表对应的中文短机型（未知机器为 unknown 且 recipeMap 保留原表 id）；multiblock 是否多方块；mode 是 machineMode 数字字符串（无模式切换为 null）；recipeMap 是配方表 id；tier 是有效配方供电档位（按可用电压与电流计算，双 HV 大化反为 EV，不是原始仓级；未知为 unknown，非机器为 none）；energyHatchTiers 是原始能源输入仓档位数组（双 HV 为 [HV,HV]，单方块或无能源仓为 []）。unknown 不能当成满足要求。"
                    + "config.circuit 三态：没有 config 键 = 不支持电路槽；circuit 0 = 支持但空着；circuit N = 已配置。真实电路物品要看 contents。"
                    + "contents 只列非空槽；空槽看 emptySlots（slots 里声明过但 contents 里没有的槽位键）。"
                    + "depth 的 summary 只给统计；standard 给全部字段；full 目前与 standard 输出相同，保留给将来的排错字段，尚无可用的额外内容。"
                    + "coverage 四值含义：gt_single 单方块机器 / gt_multiblock 多方块 / inventory 普通容器 / unknown 不认识。"
                    + "state 里是 phase / progress{now,total} / recipe / check / shutdown，后两个是不同字段：check 是「这一轮为什么没做」（机器还在），shutdown 是「已被强制停机」（如 power_loss / structure_incomplete / no_repair）。"
                    + "check 原样取 GT 的检查结果 id（如 success / no_recipe / insufficient_power / item_output_full），不翻译也不带参数：缺多少 EU、缺哪种催化剂这类细节不会出现在这里，要结合 contents 与 recipe 自己推。"
                    + "单方块机器没有这个字段，check 恒为 null，只能靠 progress 判断在不在跑。"
                    + "check 是开放集合：GT 与各附属模组都可能注册新 id，内核不做白名单、原样抛出。不要按固定枚举判断，遇到不认识的值按 idle 处理并照原样展示。"
                    + "phase 只有三条规则：success 或有进度 = running；check 以 _output_full 结尾或以 insufficient_ 开头 = blocked；其余（含 no_recipe、no_water、missing_item 这类等料）= idle。"
                    + "virtualCircuit 是选路电路槽数组（仅 standard/full，非 GT 方块可能省略）：每项 {hatch,slot,supported,circuit,status}；单方块 hatch=null，多方块只列允许选路的真实仓（hatch 为 hatches[].id），无槽是 []。"
                    + "virtualCircuit.status：empty 空着（circuit=0）/ configured 已配置（circuit=N）/ unknown 读不到（circuit=null，不能当成空着；supported=false 时也不能设）/ unsupported GT 明确不允许选（supported=false）。"
                    + "它只说明能否直接设置虚拟选路电路，不替代真实消耗件：supported=true 的槽可用 run_set_circuit 设电路号，无需制作、合成或搬运真实选路电路；真实消耗的电路板另算库存。"
                    + "cleanroom 是机器超净间环境（仅 standard/full，非 GT 方块可能省略）：{status,reason,requirementMet,cleannessPercent}。"
                    + "status：ok 达标（requirementMet=true）/ missing 没接入超净间 / invalid 超净间结构无效或不完整 / zero 有效但洁净度为 0 / bypassed 被服务端显式豁免覆盖（按 100% 算）/ not_applicable 不参与超净机制（requirementMet=null）/ unknown 读不到（requirementMet=null，不能当成满足）。"
                    + "cleannessPercent 是 0–100；低于 100 时产物可能被随机吞掉，reason 给中文原因。它只判机器环境，空闲时也判定，不保证当前配方能启动（材料、电压等另看别的字段）。"
                    + "hatches[] 每项带 color（规范名 white…black，uncolored 未染色，unknown 读不到）、colorId（GT 染料编号：-1 未染色、0 黑、1 红、…、15 白；读不到为 null，不能当成未染色）、sharedWith（[{id,name,hatch}]，同控制台已加载范围内共用该仓的其他机器；hatch 是对方机器探测可见的全部仓键，含 ME/压缩/多输入等，不只限可搬运仓；无共用为 []）。"
                    + "所有档位顶层都有 hatchCoverage {hatches,shared,checkedBindings,incompleteIds}：hatches 本次仓总数、shared 有共用的仓数、checkedBindings 成功核对的同维度其他绑定数、incompleteIds 没核对上的绑定 id；sharedWith 只覆盖已核对的同控制台加载范围，不等于全局，也不改变权限、不会加载区块；summary 档只有 hatchCoverage 统计，不含 hatches 明细。"
                    + "没有批量版本；先 run_list_bindings 看全，再对关键机器逐个 probe，depth=summary 只回种类与总数，最省体积。",
                schema(probeProperties, Collections.singletonList("console"))));
        Map<String, Object> listProperties = new LinkedHashMap<>();
        listProperties.put("console", property("string", "库存读取所用的控制台令牌（UUID）。", 64));
        listProperties
            .put("target", property("string", "all（默认）| bindings | ae | 绑定 id。all/bindings 是目录视图，其余是明细视图。", 64));
        listProperties.put(
            "channel",
            property(
                "string",
                "item | fluid | all，默认 all；channel=fluid 时 items 与 itemsTruncated 两个键整个不出现（不是空数组），channel=item 时 fluids 与 fluidsTruncated 同理；目录视图下非选中通道的 itemsTotal/itemsKinds/itemsCount（或 fluidsTotal/fluidsKinds/fluidsCount）也不出现。",
                256));
        listProperties.put("merge", property("boolean", "是否合并跨槽的同种物品，默认 true。", 0));
        listProperties.put("nbt", property("boolean", "是否按 NBT token 拆分条目，默认 false。", 0));
        listProperties.put("offset", boundedInteger("条目偏移，仅明细视图。", 0, 1_000_000));
        listProperties.put("limit", boundedInteger("每页条数（目录默认 20 / 明细默认 50，上限 200）。", 0, 200));
        result.add(
            new ToolDefinition(
                RUN_LIST_ITEMS_TOOL,
                "浏览库存。target=all|bindings 每个来源一行（只给种类与总数）；target=ae 或绑定 id 给出该来源的物品与流体，分页。用来看大概；找具体物品请用 run_find_items。想一次看多个来源里同一样东西，用 run_find_items 的 queries。"
                    + "channel=fluid 时 items 与 itemsTruncated 两个键整个不出现（不是空数组），channel=item 时 fluids 与 fluidsTruncated 同理。"
                    + "数量字段可能是数字，也可能是带 k/M/G/T/P/E 后缀的字符串（例如 4.50P、2304）；不要只按纯数字解析，统一按字符串读取，否则遇到后缀会得到 NaN。只读。",
                schema(listProperties, Collections.singletonList("console"))));
        Map<String, Object> findProperties = new LinkedHashMap<>();
        findProperties.put("console", property("string", "检索所用的控制台令牌（UUID）。", 64));
        findProperties.put(
            "query",
            property(
                "string",
                "NEI 搜索词（普通、通配符、r/正则/、@模组、$矿词、#tooltip）或契约 id（如 item:minecraft:iron_ingot:0）。先在本地转成 id，再到服务端统计。可直接传契约 id 精确匹配，推荐。",
                256));
        findProperties.put(
            "queries",
            stringArray(
                "一次查多个搜索词或契约 id 的数组，与 query 二选一，最多 32 个；结果合并成一张表。matched 是合并去重后的 id 数（不等于各项之和），matchedByQuery 是每个词各自命中的 id，offset/limit 作用于合并表。",
                MAX_QUERIES));
        findProperties.put("target", property("string", "all（默认）| bindings | ae | 绑定 id。", 64));
        findProperties.put(
            "channel",
            property(
                "string",
                "item | fluid | all，默认 all；channel=fluid 时 items 与 itemsTruncated 两个键整个不出现（不是空数组），channel=item 时 fluids 与 fluidsTruncated 同理；目录视图下非选中通道的 itemsTotal/itemsKinds/itemsCount（或 fluidsTotal/fluidsKinds/fluidsCount）也不出现。",
                256));
        findProperties.put("merge", property("boolean", "是否合并跨槽的同种物品，默认 true。", 0));
        findProperties.put("nbt", property("boolean", "是否按 NBT token 拆分条目，默认 false。", 0));
        findProperties.put("offset", boundedInteger("条目偏移。", 0, 1_000_000));
        findProperties.put("limit", boundedInteger("每页条数（默认 20，上限 50）。", 0, 50));
        findProperties.put("sourceLimit", boundedInteger("每个物品最多列几个来源（默认 10，上限 50）。", 0, 50));
        result.add(
            new ToolDefinition(
                RUN_FIND_ITEMS_TOOL,
                "查物品在哪、有多少，覆盖全部绑定方块与 ME 网络。批量核对多个原料用 queries（最多 32 个），一次查完，不要一个个查。建议直接传契约 id（item:… / fluid:…）做精确匹配，传名字会模糊命中多个同名变体；名字匹配可用 @模组、$矿词、r/正则/。返回 matched / found / returned 与逐物品来源计数，matched 很大时请缩小查询。这是「X 在哪」的默认工具。"
                    + "channel=fluid 时 items 与 itemsTruncated 两个键整个不出现（不是空数组），channel=item 时 fluids 与 fluidsTruncated 同理。"
                    + "数量字段可能是数字，也可能是带 k/M/G/T/P/E 后缀的字符串（例如 4.50P、2304）；不要只按纯数字解析，统一按字符串读取，否则遇到后缀会得到 NaN。只读。",
                schema(findProperties, Collections.singletonList("console"))));
        Map<String, Object> moveProperties = new LinkedHashMap<>();
        moveProperties.put("console", property("string", "搬运所用的控制台令牌（UUID）。", 64));
        moveProperties.put("from", property("string", "来源：run_list_bindings 给的绑定 id，或 ae 表示 ME 网络。", 64));
        moveProperties.put("to", property("string", "目标：run_list_bindings 给的绑定 id，或 ae 表示 ME 网络。", 64));
        moveProperties.put("item", property("string", "要搬的东西的契约 id：item:<注册名>:<meta> 或 fluid:<名字>。", 256));
        moveProperties.put("count", boundedInteger("搬多少：物品按件，流体按 mB。必填。这是愿望，不是保证。", 1, Integer.MAX_VALUE));
        moveProperties.put(
            "nbt",
            property("string", "run_list_items 或 run_find_items 在 nbt=true 时给的 NBT token。省略则搬任意 NBT 变体。", 32));
        moveProperties.put("fromSlot", property("string", "可选的来源位置键，如 3 或 h1:3。", 32));
        moveProperties.put("toSlot", property("string", "可选的目标位置键，如 5 或 h1:3。", 32));
        moveProperties.put("fromHatch", property("string", "仅流体：来源仓键 h1、h2…，以 run_probe 为准。省略则自动挑。", 32));
        moveProperties.put("toHatch", property("string", "仅流体：目标仓键 h1、h2…，以 run_probe 为准。省略则自动挑。", 32));
        moveProperties.put(
            "toColor",
            moveColorProperty(
                "可选，仅用于多方块目标（物品、流体通用）：只自动投这个颜色的仓。只能是规范小写名之一；uncolored 表示只匹配未染色仓。省略时只自动投未染色仓；明确给 toSlot/toHatch 选中染色仓是例外，但两者同时给必须颜色一致，冲突不取料。显式空串、非法颜色或给非多方块目标传色都报 bad_argument。"));
        moveProperties.put("steps", boundedInteger("回执里最多列几条步骤（默认 20，0 = 不列，上限 200）。", 0, 200));
        result.add(
            new ToolDefinition(
                RUN_MOVE_TOOL,
                "在绑定方块和/或 ME 网络之间搬一种物品或流体。单 tick 执行，可能只搬一部分：失败时先看 moved/sourceLeft 再重试。搬之前用 run_list_items 看目标是否为空。先用 run_find_items 找 id。会有意绕过面、盖板与输入限制，所以搬成功不等于机器会用——不确定就用 run_probe 看。"
                    + "颜色安全：toColor 仅用于多方块目标（物品、流体通用），只接受规范小写颜色名或 uncolored；省略时只自动投未染色仓，明确给 toSlot/toHatch 选中某个仓时才是例外。同时给 toColor 与明确仓槽必须颜色一致，冲突回 color_conflict（带 hatchColors:[{hatch,color}]）且零搬运；容量不足不跨色，unknown 不当作未染色。显式空串、非法颜色或给单方块/箱子/ME 传色都报 bad_argument。"
                    + "旧内核没有带 toColor 的 move 重载时，桥会拒绝本次搬运（bridge_mismatch），不会退回旧重载。run_clean 与 run_collect 不按颜色筛选，仍处理所有颜色。",
                schema(moveProperties, java.util.Arrays.asList("console", "from", "to", "item", "count")),
                false));
        Map<String, Object> cleanProperties = new LinkedHashMap<>();
        cleanProperties.put("console", property("string", "控制台令牌。可从控制台方块或绑定杖取得。", 64));
        cleanProperties.put("from", property("string", "来源 GT 机器的绑定 id。必须是单方块机器或已成形多方块控制器；普通容器会被拒绝。", 64));
        cleanProperties.put("to", property("string", "可选目标：ae 或绑定容器 id。省略时先 ME 网络，再按绑定顺序找容器。机器永远不能作目标。", 64));
        cleanProperties.put("scope", property("string", "清什么：items、fluids 或 both（默认 both）。", 16));
        cleanProperties.put("kindsLimit", boundedInteger("最多允许多少种内容（内核默认 200）。", 0, Integer.MAX_VALUE));
        cleanProperties.put("maxItem", boundedInteger("单种物品上限（内核默认 10000）。", 0, Integer.MAX_VALUE));
        cleanProperties.put("maxFluid", boundedInteger("单种流体上限，单位 mB（内核默认 10000）。", 0, Integer.MAX_VALUE));
        cleanProperties.put("steps", boundedInteger("回执里最多列几条步骤（默认 20，0 = 不列，上限 200）。", 0, 200));
        result.add(
            new ToolDefinition(
                RUN_CLEAN_TOOL,
                "工作前清场：把一台 GT 机器输入/输出槽与罐里的东西清到 ME 网络或绑定容器，让工作区为下一步腾空。机器运行中会拒绝。蓄水仓这类自动补充的舱室会跳过并报告。清场不按仓颜色筛选，所有颜色的仓都处理。跨 tick 执行：超过两秒会返回 running + 工单号，用 job_status 轮询。遇到第一个失败就停，且不回滚已经搬走的部分——重试前先读 steps。取消只返回 cancelled，重试前先看现场。",
                schema(cleanProperties, java.util.Arrays.asList("console", "from")),
                false));
        Map<String, Object> circuitProperties = new LinkedHashMap<>();
        circuitProperties.put("console", property("string", "控制台令牌。可从控制台方块或绑定杖取得。", 64));
        circuitProperties.put("target", property("string", "GT 机器的绑定 id：单方块机器或已成形多方块控制器。", 64));
        circuitProperties.put("circuit", boundedInteger("电路号：0 清空，1–24 设为对应编程电路。", 0, 24));
        result.add(
            new ToolDefinition(
                RUN_SET_CIRCUIT_TOOL,
                "配一台 GT 机器的虚拟电路板槽：0 清空，1–24 设为对应编程电路（选路电路）。先看 run_probe 的 virtualCircuit 数组确认各槽 {hatch,slot,supported,circuit,status} 与当前值；supported=true 的槽才可直接设，unsupported/unknown 不要当成可设。这是虚拟配置，无需制作、合成或搬运选路电路；配方结果里 routingCircuit:true 的输入若由支持虚拟槽的机器加工，直接设电路号即可。真实消耗的电路板（数量大于 0 的库存物品）或机器不支持虚拟槽时，才按真实物品用 run_move 搬。单方块写它自己的电路槽；多方块把所有输入总线与特殊仓统一设成同一号（控制器本身没有电路槽）。只碰 getCircuitSlot() 那一格，不扫描普通槽位、不碰真实物品。机器运行中会拒绝。失败即停，不回滚已经写好的槽；会覆盖旧电路且不返还旧编程电路。控制台队列是轮转的：run_clean 跨 tick 期间排队的 run_set_circuit 可能穿插，等 job 结束再改电路。",
                schema(circuitProperties, java.util.Arrays.asList("console", "target", "circuit")),
                false));
        Map<String, Object> collectProperties = new LinkedHashMap<>();
        collectProperties.put("console", property("string", "控制台令牌。可从控制台方块或绑定杖取得。", 64));
        collectProperties.put("target", property("string", "被值守的 GT 机器绑定 id：单方块机器或已成形多方块控制器。", 64));
        collectProperties.put("to", property("string", "可选目标：ae 或绑定容器 id。省略时先 ME 网络，再按绑定顺序找容器。机器永远不能作目标。", 64));
        collectProperties.put(
            "expect",
            stringArray("可选的主产物名单：契约 id 数组，如 item:minecraft:iron_ingot:0 或 fluid:steam。只作告警用，不拦搬运。", 64));
        collectProperties.put("idleTicks", boundedInteger("连续多少 tick 没动静算机器停了，默认 20（一秒）；小于等于 0 用缺省。", 0, 2_000));
        collectProperties.put("channel", property("string", "收什么：item、fluid 或 all（默认 all）。", 8));
        collectProperties.put("stepsLimit", boundedInteger("回执里最多列几条搬运步骤（默认 20，0 = 不列，上限 200）。", 0, 200));
        result.add(
            new ToolDefinition(
                RUN_COLLECT_TOOL,
                "值守收产物：机器还在跑就一直盯输出，有东西就搬到 ME 网络或绑定容器，直到机器停住。机器运行中也能调用，这是它和 run_clean 的分工。每步先读输出、搬空后才看机器状态，所以输出满导致的停不会被误判成故障。返回 {state, reason, rounds, collected, unexpected, machine, stepCount, steps}：collected 是按 id 汇总的已收清单，unexpected 是 expect 名单外的产物。超过两秒会回 running + 工单号，用 job_status 查进度与已收清单。数量只记账，不按数量结束。"
                    + "machine.check 的口径与 run_probe 相同：单方块恒为 null，取值是开放集合（GT 与附属模组都能加新 id），不认识的值按 idle 看，不要当固定枚举。收取不按仓颜色筛选，所有颜色的仓都处理。",
                schema(collectProperties, java.util.Arrays.asList("console", "target")),
                false));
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
                        moveColorArgument(arguments.get("toColor")),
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
            if (RUN_SET_CIRCUIT_TOOL.equals(name)) {
                int circuit = integerArgument(arguments, "circuit", -1, 0, 24);
                if (circuit < 0) {
                    throw new ToolExecutionException("bad_argument", "circuit must be an integer between 0 and 24.");
                }
                return bridgeResult(
                    KernelClient
                        .setCircuit(requireString(arguments, "console"), requireString(arguments, "target"), circuit));
            }
            if (RUN_COLLECT_TOOL.equals(name)) {
                return bridgeResult(
                    KernelClient.collect(
                        requireString(arguments, "console"),
                        requireString(arguments, "target"),
                        stringArgument(arguments, "to"),
                        jsonArrayArgument(stringListArgument(arguments, "expect")),
                        stringArgument(arguments, "channel"),
                        integerArgument(arguments, "idleTicks", 0, 0, 2_000),
                        integerArgument(arguments, "stepsLimit", 20, 0, 200)));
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
        String target = stringArgument(arguments, "target");
        List<String> targets = stringListArgument(arguments, "targets");
        if (targets.size() > MAX_TARGETS) {
            throw new ToolExecutionException("bad_argument", "targets must list at most " + MAX_TARGETS + " ids.");
        }
        if (target != null && !targets.isEmpty()) {
            throw new ToolExecutionException("bad_argument", "give either target or targets, not both.");
        }
        if (target == null && targets.isEmpty()) {
            throw new ToolExecutionException("bad_argument", "target or targets is required.");
        }
        String type = stringArgument(arguments, "type");
        int offset = integerArgument(arguments, "offset", 0, 0, 1_000_000);
        int limit = integerArgument(arguments, "limit", RecipeLookup.DEFAULT_LIMIT, 1, RecipeLookup.MAX_LIMIT);
        int groups = integerArgument(arguments, "limitGroups", RecipeLookup.DEFAULT_GROUPS, 1, RecipeLookup.MAX_GROUPS);
        List<String> terms = target == null ? targets : Collections.singletonList(target);
        boolean compare = direction == RecipeDirection.RECIPES && arguments.get("limitPerGroup") == null;
        int perGroup = integerArgument(
            arguments,
            "limitPerGroup",
            compare ? TARGET_PREVIEWS : 0,
            0,
            RecipeLookup.MAX_PER_GROUP);
        int samples = compare ? defaultSamples(terms.size()) : groups * perGroup;
        int pageLimit = type == null || type.isBlank() ? samples : limit;
        int previewChars = compare ? BATCH_PREVIEW_CHARS / terms.size() : Integer.MAX_VALUE;
        try {
            List<Map<String, Object>> results = LookupQueue.submit(() -> {
                List<Map<String, Object>> collected = new ArrayList<>(terms.size());
                for (String term : terms) {
                    collected.add(lookupOne(direction, term, type, offset, pageLimit, groups, perGroup, previewChars));
                }
                return collected;
            }, LOOKUP_TIMEOUT_MILLIS);
            if (results.size() > 1) shareMachines(results);
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("results", results);
            return out;
        } catch (TimeoutException timeout) {
            throw new ToolExecutionException("timeout", "The lookup queue did not finish before the deadline.");
        }
    }

    /** 给已校验的非空目标列表均分样本，不让批量查询按目标数放大上限。 */
    static int defaultSamples(int targets) {
        return Math.min(TARGET_PREVIEWS, BATCH_PREVIEWS / targets);
    }

    /** 仅在本次查询内复用完全相同的非空机器清单，不假设相同类型必然对应同一批机器。 */
    static void shareMachines(List<Map<String, Object>> results) {
        Map<List<?>, Object> owners = new LinkedHashMap<>();
        for (Map<String, Object> entry : results) {
            if (!(entry.get("machines") instanceof List<?>machines) || machines.isEmpty()) continue;
            Object previous = owners.putIfAbsent(machines, entry.get("target"));
            if (previous == null) continue;
            entry.remove("machines");
            entry.put("machinesFrom", previous);
        }
    }

    /**
     * 查一个目标，失败也只把这一项变成错误条目。
     *
     * <p>
     * 批量查询里单个目标非法不应拖垮整批：好的照常返回，坏的只带 error。单目标与批量走同一条路径，
     * 因此两种调用的返回形状完全一致。
     * </p>
     *
     * @param direction    查询方向。
     * @param term         目标契约 id。
     * @param type         锁定的配方类型。
     * @param offset       配方偏移。
     * @param limit        每页条数。
     * @param groups       摘要类型上限。
     * @param perGroup     每组预览条数。
     * @param previewChars 默认比较的单目标样本字符额度。
     * @return 单个目标的结果或错误条目。
     */
    private static Map<String, Object> lookupOne(RecipeDirection direction, String term, String type, int offset,
        int limit, int groups, int perGroup, int previewChars) {
        try {
            return RecipeLookup.find(direction, term, type, offset, limit, groups, perGroup, previewChars);
        } catch (ToolExecutionException expected) {
            return recipeError(term, expected.getCode(), expected.getMessage());
        } catch (RuntimeException failure) {
            LOG.warn("配方查询失败：{}", term, failure);
            return recipeError(term, "lookup_failed", "The recipe lookup failed.");
        }
    }

    /**
     * 生成批量查询里的单项错误条目。
     *
     * @param target  目标契约 id。
     * @param code    错误码。
     * @param message 错误说明。
     * @return 带 target 与 error 的结果条目。
     */
    private static Map<String, Object> recipeError(String target, String code, String message) {
        Map<String, Object> error = new LinkedHashMap<>();
        error.put("code", code);
        error.put("message", message);
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("target", target);
        item.put("error", error);
        return item;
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
        String query = stringArgument(arguments, "query");
        List<String> queries = stringListArgument(arguments, "queries");
        if (queries.size() > MAX_QUERIES) {
            throw new ToolExecutionException("bad_argument", "queries must list at most " + MAX_QUERIES + " terms.");
        }
        if (query != null && !queries.isEmpty()) {
            throw new ToolExecutionException("bad_argument", "give either query or queries, not both.");
        }
        if (query == null && queries.isEmpty()) {
            throw new ToolExecutionException("bad_argument", "query or queries is required.");
        }
        boolean batch = query == null;
        List<String> terms = batch ? queries : Collections.singletonList(query);
        String target = stringArgument(arguments, "target");
        String channel = stringArgument(arguments, "channel");
        boolean merge = booleanArgument(arguments, "merge", true);
        boolean nbt = booleanArgument(arguments, "nbt", false);
        int offset = integerArgument(arguments, "offset", 0, 0, 1_000_000);
        int limit = integerArgument(arguments, "limit", 0, 0, 50);
        int sourceLimit = integerArgument(arguments, "sourceLimit", 0, 0, 50);
        MatchSummary summary;
        try {
            summary = LookupQueue.submit(() -> matchAll(terms), LOOKUP_TIMEOUT_MILLIS);
        } catch (TimeoutException timeout) {
            throw new ToolExecutionException("timeout", "The lookup queue did not finish before the deadline.");
        } catch (ToolExecutionException expected) {
            throw expected;
        } catch (Exception other) {
            throw new ToolExecutionException("lookup_failed", "The local item lookup failed.");
        }
        List<String> ids = summary.ids();
        if (ids.isEmpty()) {
            Map<String, Object> empty = new LinkedHashMap<>();
            if (batch) {
                empty.put("queries", terms);
            } else {
                empty.put("query", query);
            }
            empty.put("matched", 0);
            empty.put("found", 0);
            empty.put("returned", 0);
            empty.put("items", Collections.emptyList());
            if (batch) empty.put("matchedByQuery", summary.byQuery());
            return empty;
        }
        int sent = Math.min(ids.size(), KERNEL_MAX_IDS);
        JsonArray array = new JsonArray();
        for (int index = 0; index < sent; index++) {
            array.add(new JsonPrimitive(ids.get(index)));
        }
        Map<String, Object> result = bridgeResult(
            KernelClient.findItems(
                console,
                batch ? "" : query,
                summary.matched(),
                array.toString(),
                target,
                channel,
                merge,
                nbt,
                offset,
                limit,
                sourceLimit));
        if (!batch) {
            if (sent < ids.size()) result.put("idsTruncated", true);
            return result;
        }
        Map<String, Object> shaped = new LinkedHashMap<>();
        shaped.put("queries", terms);
        for (Map.Entry<String, Object> entry : result.entrySet()) {
            if ("query".equals(entry.getKey())) continue;
            shaped.put(entry.getKey(), entry.getValue());
        }
        shaped.put("matchedByQuery", summary.byQuery());
        if (sent < ids.size()) shaped.put("idsTruncated", true);
        return shaped;
    }

    /**
     * 批量匹配的汇总：合并去重后的 id 清单、每个查询词各自命中的 id、以及给内核的 matched。
     *
     * @param ids     合并去重后的 id
     * @param byQuery 每个查询词命中的 id
     * @param matched 单查询是 NEI 的命中总数，批量是合并去重后的 id 数
     */
    private record MatchSummary(List<String> ids, Map<String, List<String>> byQuery, int matched) {}

    /**
     * 逐个查询词跑本地匹配，合并 id 集合，只让内核统计一次。
     *
     * @param terms 查询词
     * @return 汇总
     * @throws ToolExecutionException 物品表未就绪或查询词非法
     */
    private static MatchSummary matchAll(List<String> terms) throws ToolExecutionException {
        LinkedHashSet<String> merged = new LinkedHashSet<>();
        Map<String, List<String>> byQuery = new LinkedHashMap<>();
        int singleTotal = 0;
        for (String term : terms) {
            ItemLookup.Match match = ItemLookup.match(term, KERNEL_MAX_IDS);
            byQuery.put(term, match.ids());
            merged.addAll(match.ids());
            singleTotal = match.total();
        }
        int matched = terms.size() == 1 ? singleTotal : merged.size();
        return new MatchSummary(List.copyOf(merged), byQuery, matched);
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
     * 取搬运的可选目标颜色：没传时返回 null 表示省略，显式空串、非字符串或非规范颜色名都拒绝。
     *
     * @param raw 入参原值
     * @return 规范颜色名；省略时为 null
     * @throws ToolExecutionException 颜色非法
     */
    static String moveColorArgument(Object raw) throws ToolExecutionException {
        if (raw == null) {
            return null;
        }
        if (!(raw instanceof String color) || !MoveColors.valid(color)) {
            throw new ToolExecutionException(
                "bad_argument",
                "toColor must be one of " + MoveColors.names() + "; omit it to auto-target uncolored hatches.");
        }
        return color;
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
     * 构造搬运颜色参数描述；可选值直接来自桥的规范名列表，和共享用例保持一致。
     *
     * @param description 说明
     * @return 参数描述
     */
    private static Map<String, Object> moveColorProperty(String description) {
        Map<String, Object> property = property("string", description, 16);
        property.put("enum", MoveColors.names());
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
     * 构造字符串数组型参数描述。
     *
     * @param description 说明
     * @param maxItems    最多几项
     * @return 参数描述
     */
    private static Map<String, Object> stringArray(String description, int maxItems) {
        Map<String, Object> property = new LinkedHashMap<>();
        property.put("type", "array");
        property.put("description", description);
        property.put("maxItems", maxItems);
        Map<String, Object> items = new LinkedHashMap<>();
        items.put("type", "string");
        property.put("items", items);
        return property;
    }

    /**
     * 取一个字符串数组参数。
     *
     * @param arguments 入参
     * @param name      参数名
     * @return 清单；缺省时为空清单
     * @throws ToolExecutionException 不是字符串数组，或某一项为空
     */
    private static List<String> stringListArgument(Map<String, Object> arguments, String name)
        throws ToolExecutionException {
        Object value = arguments.get(name);
        if (value == null) {
            return Collections.emptyList();
        }
        if (!(value instanceof List<?>list)) {
            throw new ToolExecutionException("bad_argument", name + " must be an array of strings.");
        }
        List<String> result = new ArrayList<>();
        for (Object item : list) {
            if (!(item instanceof String text) || text.isEmpty()) {
                throw new ToolExecutionException("bad_argument", name + " must be an array of strings.");
            }
            result.add(text);
        }
        return result;
    }

    /**
     * 把字符串清单写成 JSON 数组文本；空清单给空串，表示不检查。
     *
     * @param values 清单
     * @return JSON 数组文本或空串
     */
    private static String jsonArrayArgument(List<String> values) {
        if (values.isEmpty()) {
            return "";
        }
        JsonArray array = new JsonArray();
        for (String value : values) {
            array.add(new JsonPrimitive(value));
        }
        return array.toString();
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

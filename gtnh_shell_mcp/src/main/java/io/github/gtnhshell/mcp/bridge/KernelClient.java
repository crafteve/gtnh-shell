package io.github.gtnhshell.mcp.bridge;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;

import io.github.gtnhshell.mcp.McpMod;
import io.github.gtnhshell.mcp.protocol.ToolExecutionException;

/**
 * 桥的客户端：用反射找到内核门面，把请求送过去，把 JSON 文本收回成表。
 *
 * <p>
 * 不编译期依赖内核：内核没装时只装桥也能正常启动，调用时才报 {@code kernel_absent}。
 * 反射必须显式用桥自己的类加载器，HTTP 线程上的 context classloader 可能取不到模组类。
 */
public final class KernelClient {

    /** 门面类名，契约冻结项。 */
    private static final String BRIDGE_CLASS = "io.github.gtnhshell.kernel.bridge.KernelBridge";

    /** 列绑定表的方法名。 */
    private static final String METHOD_LIST_BINDINGS = "listBindings";

    /** 查工单的方法名。 */
    private static final String METHOD_JOB_STATUS = "jobStatus";

    /** 取消工单的方法名。 */
    private static final String METHOD_JOB_CANCEL = "jobCancel";

    /** 列工单的方法名。 */
    private static final String METHOD_JOB_LIST = "jobList";

    /** 探方块的方法名。 */
    private static final String METHOD_PROBE = "probe";

    /** 列库存的方法名。 */
    private static final String METHOD_LIST_ITEMS = "listItems";

    /** 查找库存的方法名。 */
    private static final String METHOD_FIND_ITEMS = "findItems";

    /** 搬运的方法名。 */
    private static final String METHOD_MOVE = "move";

    /** 清场的方法名。 */
    private static final String METHOD_CLEAN = "clean";

    /** 配电路的方法名。 */
    private static final String METHOD_SET_CIRCUIT = "setCircuit";

    /** 值守收产物的方法名。 */
    private static final String METHOD_COLLECT = "collect";

    private static final Logger LOG = LogManager.getLogger("gtnh_shell_mcp");

    /** 列绑定表的方法。 */
    private static Method cachedListBindings;

    /** 查工单的方法。 */
    private static Method cachedJobStatus;

    /** 取消工单的方法。 */
    private static Method cachedJobCancel;

    /** 列工单的方法。 */
    private static Method cachedJobList;

    /** 探方块的方法。 */
    private static Method cachedProbe;

    /** 列库存的方法。 */
    private static Method cachedListItems;

    /** 查找库存的方法。 */
    private static Method cachedFindItems;

    /** 搬运的方法。 */
    private static Method cachedMove;

    /** 解析带颜色搬运方法失败的原因，只算一次。 */
    private static ToolExecutionException cachedMoveFailure;

    /** 清场的方法。 */
    private static Method cachedClean;

    /** 配电路的方法。 */
    private static Method cachedSetCircuit;

    /** 值守收产物的方法。 */
    private static Method cachedCollect;

    /** 解析失败原因，只算一次。 */
    private static ToolExecutionException cachedFailure;

    /** 是否已尝试解析。 */
    private static boolean resolved;

    private KernelClient() {}

    /**
     * 调内核列出某个控制台的全部绑定。
     *
     * @param console 控制台令牌
     * @return 内核返回的 JSON 文本
     * @throws ToolExecutionException 桥不可用或内核抛异常
     */
    public static String listBindings(String console) throws ToolExecutionException {
        return invoke(method(METHOD_LIST_BINDINGS), console);
    }

    /**
     * 调内核清场。
     *
     * @param console    控制台令牌
     * @param from       来源绑定 id
     * @param to         目标绑定 id 或 ae，可为 null
     * @param scope      items / fluids / both，可为 null
     * @param kindsLimit 种类上限，非正数用内核缺省
     * @param maxItem    单种物品上限，非正数用内核缺省
     * @param maxFluid   单种流体上限，非正数用内核缺省
     * @param steps      回执清单条数，负数用内核缺省
     * @return 内核返回的 JSON 文本
     * @throws ToolExecutionException 桥不可用或内核抛异常
     */
    public static String clean(String console, String from, String to, String scope, int kindsLimit, long maxItem,
        long maxFluid, int steps) throws ToolExecutionException {
        return invoke(
            method(METHOD_CLEAN),
            console,
            from,
            to == null ? "" : to,
            scope == null ? "" : scope,
            kindsLimit,
            maxItem,
            maxFluid,
            steps);
    }

    /**
     * 调内核配电路。
     *
     * @param console 控制台令牌
     * @param target  绑定 id
     * @param circuit 0–24；0 清空
     * @return 内核返回的 JSON 文本
     * @throws ToolExecutionException 桥不可用或内核抛异常
     */
    public static String setCircuit(String console, String target, int circuit) throws ToolExecutionException {
        return invoke(method(METHOD_SET_CIRCUIT), console, target, circuit);
    }

    /**
     * 调内核值守收产物。
     *
     * @param console    控制台令牌
     * @param target     目标机器绑定 id
     * @param to         目标绑定 id 或 ae，可为 null
     * @param expectJson expect 名单的 JSON 数组文本，可为 null
     * @param channel    item / fluid / all，可为 null
     * @param idleTicks  空闲判定（tick），非正数用内核缺省
     * @param stepsLimit 回执清单条数，负数用内核缺省
     * @return 内核返回的 JSON 文本
     * @throws ToolExecutionException 桥不可用或内核抛异常
     */
    public static String collect(String console, String target, String to, String expectJson, String channel,
        int idleTicks, int stepsLimit) throws ToolExecutionException {
        return invoke(
            method(METHOD_COLLECT),
            console,
            target,
            to == null ? "" : to,
            expectJson == null ? "" : expectJson,
            channel == null ? "" : channel,
            idleTicks,
            stepsLimit);
    }

    /**
     * 调内核查询一张工单。
     *
     * @param console 控制台令牌
     * @param job     工单号
     * @return 内核返回的 JSON 文本
     * @throws ToolExecutionException 桥不可用或内核抛异常
     */
    public static String jobStatus(String console, String job) throws ToolExecutionException {
        return invoke(method(METHOD_JOB_STATUS), console, job);
    }

    /**
     * 调内核取消一张工单。
     *
     * @param console 控制台令牌
     * @param job     工单号
     * @return 内核返回的 JSON 文本
     * @throws ToolExecutionException 桥不可用或内核抛异常
     */
    public static String jobCancel(String console, String job) throws ToolExecutionException {
        return invoke(method(METHOD_JOB_CANCEL), console, job);
    }

    /**
     * 调内核列出某个控制台下的工单。
     *
     * @param console 控制台令牌
     * @return 内核返回的 JSON 文本
     * @throws ToolExecutionException 桥不可用或内核抛异常
     */
    public static String jobList(String console) throws ToolExecutionException {
        return invoke(method(METHOD_JOB_LIST), console);
    }

    /**
     * 调内核探一个方块。
     *
     * @param console 控制台令牌
     * @param target  绑定 id；按坐标探测时传空串
     * @param dim     坐标探测时的维度
     * @param x       坐标探测时的 x
     * @param y       坐标探测时的 y
     * @param z       坐标探测时的 z
     * @param depth   详细程度
     * @return 内核返回的 JSON 文本
     * @throws ToolExecutionException 桥不可用或内核抛异常
     */
    public static String probe(String console, String target, int dim, int x, int y, int z, String depth)
        throws ToolExecutionException {
        return invoke(method(METHOD_PROBE), console, target, dim, x, y, z, depth);
    }

    /**
     * 调内核列库存。
     *
     * @param console 控制台令牌
     * @param target  all / bindings / ae / 绑定 id
     * @param channel item / fluid / all
     * @param merge   是否合并同名物品
     * @param nbt     是否按 NBT 拆组
     * @param offset  分页偏移
     * @param limit   每页条数
     * @return 内核返回的 JSON 文本
     * @throws ToolExecutionException 桥不可用或内核抛异常
     */
    public static String listItems(String console, String target, String channel, boolean merge, boolean nbt,
        int offset, int limit) throws ToolExecutionException {
        return invoke(
            method(METHOD_LIST_ITEMS),
            console,
            target == null ? "" : target,
            channel == null ? "" : channel,
            merge,
            nbt,
            offset,
            limit);
    }

    /**
     * 调内核搬东西。
     *
     * @param console   控制台令牌
     * @param from      来源：绑定 id 或 ae
     * @param to        目标：绑定 id 或 ae
     * @param item      契约 id
     * @param count     数量；流体按 mB
     * @param nbt       NBT token，可为 null
     * @param fromSlot  来源槽位键（物品），可为 null
     * @param toSlot    目标槽位键（物品），可为 null
     * @param fromHatch 来源仓号（流体），可为 null
     * @param toHatch   目标仓号（流体），可为 null
     * @param toColor   目标仓颜色规范名；null 表示省略（默认只投未染色仓，明确仓槽时由内核处理例外）
     * @param steps     清单返回条数
     * @return 内核返回的 JSON 文本
     * @throws ToolExecutionException 桥不可用或内核抛异常
     */
    public static String move(String console, String from, String to, String item, long count, String nbt,
        String fromSlot, String toSlot, String fromHatch, String toHatch, String toColor, int steps)
        throws ToolExecutionException {
        return invoke(
            moveMethod(),
            console,
            from,
            to,
            item,
            count,
            nbt == null ? "" : nbt,
            fromSlot == null ? "" : fromSlot,
            toSlot == null ? "" : toSlot,
            fromHatch == null ? "" : fromHatch,
            toHatch == null ? "" : toHatch,
            toColor,
            steps);
    }

    /**
     * 调内核在库存里找东西。
     *
     * @param console     控制台令牌
     * @param query       原始查询词
     * @param matched     NEI 匹配到的 id 数
     * @param idsJson     id 清单的 JSON 数组文本
     * @param target      all / bindings / ae / 绑定 id
     * @param channel     item / fluid / all
     * @param merge       是否合并同名物品
     * @param nbt         是否按 NBT 拆组
     * @param offset      条目偏移
     * @param limit       每页条目数
     * @param sourceLimit 每个物品最多列几个来源
     * @return 内核返回的 JSON 文本
     * @throws ToolExecutionException 桥不可用或内核抛异常
     */
    public static String findItems(String console, String query, int matched, String idsJson, String target,
        String channel, boolean merge, boolean nbt, int offset, int limit, int sourceLimit)
        throws ToolExecutionException {
        return invoke(
            method(METHOD_FIND_ITEMS),
            console,
            query == null ? "" : query,
            matched,
            idsJson,
            target == null ? "" : target,
            channel == null ? "" : channel,
            merge,
            nbt,
            offset,
            limit,
            sourceLimit);
    }

    /**
     * 把内核返回的 JSON 文本解析成普通表。
     *
     * @param json JSON 文本
     * @return 解析结果
     * @throws ToolExecutionException 文本不是合法 JSON 对象
     */
    @SuppressWarnings("unchecked")
    public static Map<String, Object> parse(String json) throws ToolExecutionException {
        try {
            JsonElement element = new JsonParser().parse(json);
            Object value = convert(element);
            if (!(value instanceof Map)) {
                throw new ToolExecutionException("bad_bridge_response", "kernel bridge returned a non-object");
            }
            return (Map<String, Object>) value;
        } catch (RuntimeException e) {
            throw new ToolExecutionException("bad_bridge_response", "cannot parse kernel bridge response");
        }
    }

    /**
     * 判断错误码是不是「桥坏了」那一类。
     *
     * @param code 错误码
     * @return 传输层错误时为 true
     */
    public static boolean isTransportCode(String code) {
        return "kernel_absent".equals(code) || "bridge_mismatch".equals(code)
            || "no_server".equals(code)
            || "game_paused".equals(code)
            || "timeout".equals(code)
            || "server_stopped".equals(code)
            || "internal_error".equals(code);
    }

    /** 按名字取一个已解析的方法，必要时先解析一次。 */
    private static Method method(String name) throws ToolExecutionException {
        resolve();
        Method resolvedMethod;
        if (METHOD_LIST_BINDINGS.equals(name)) {
            resolvedMethod = cachedListBindings;
        } else if (METHOD_JOB_STATUS.equals(name)) {
            resolvedMethod = cachedJobStatus;
        } else if (METHOD_JOB_CANCEL.equals(name)) {
            resolvedMethod = cachedJobCancel;
        } else if (METHOD_JOB_LIST.equals(name)) {
            resolvedMethod = cachedJobList;
        } else if (METHOD_PROBE.equals(name)) {
            resolvedMethod = cachedProbe;
        } else if (METHOD_LIST_ITEMS.equals(name)) {
            resolvedMethod = cachedListItems;
        } else if (METHOD_FIND_ITEMS.equals(name)) {
            resolvedMethod = cachedFindItems;
        } else if (METHOD_CLEAN.equals(name)) {
            resolvedMethod = cachedClean;
        } else if (METHOD_SET_CIRCUIT.equals(name)) {
            resolvedMethod = cachedSetCircuit;
        } else if (METHOD_COLLECT.equals(name)) {
            resolvedMethod = cachedCollect;
        } else {
            resolvedMethod = null;
        }
        if (resolvedMethod == null) {
            throw new ToolExecutionException("bridge_mismatch", "kernel bridge has no " + name);
        }
        return resolvedMethod;
    }

    /**
     * 取带颜色参数的搬运门面方法。
     *
     * <p>
     * 单独解析、单独缓存：旧内核只有不带 toColor 的旧重载时只拒绝搬运，不拖垮其他只读工具，
     * 也绝不回退旧重载，避免颜色安全要求被静默忽略。
     * </p>
     *
     * @return 带 toColor 的搬运方法
     * @throws ToolExecutionException 内核不可用或缺少带颜色的重载
     */
    private static Method moveMethod() throws ToolExecutionException {
        resolve();
        synchronized (KernelClient.class) {
            if (cachedMove != null) {
                return cachedMove;
            }
            if (cachedMoveFailure != null) {
                throw cachedMoveFailure;
            }
            try {
                Class<?> type = Class.forName(BRIDGE_CLASS, true, McpMod.class.getClassLoader());
                cachedMove = findMove(type);
            } catch (ClassNotFoundException e) {
                cachedMoveFailure = new ToolExecutionException("kernel_absent", "kernel mod is not installed");
            } catch (LinkageError e) {
                cachedMoveFailure = new ToolExecutionException("bridge_mismatch", "kernel bridge linkage error");
            }
            if (cachedMoveFailure != null) {
                throw cachedMoveFailure;
            }
            return cachedMove;
        }
    }

    /**
     * 在门面类上查找带 toColor 的搬运重载，找不到就拒绝，不回退到旧签名。
     *
     * @param type 门面类
     * @return 搬运方法
     * @throws ToolExecutionException 缺少带颜色的重载或加载失败
     */
    static Method findMove(Class<?> type) throws ToolExecutionException {
        try {
            return type.getMethod(
                METHOD_MOVE,
                String.class,
                String.class,
                String.class,
                String.class,
                long.class,
                String.class,
                String.class,
                String.class,
                String.class,
                String.class,
                String.class,
                int.class);
        } catch (NoSuchMethodException e) {
            throw new ToolExecutionException(
                "bridge_mismatch",
                "kernel bridge lacks color-safe move(toColor); upgrade the kernel, refusing unsafe transfer");
        } catch (LinkageError e) {
            throw new ToolExecutionException("bridge_mismatch", "kernel bridge linkage error while resolving move");
        }
    }

    /** 反射查找门面方法，只做一次。 */
    private static synchronized void resolve() throws ToolExecutionException {
        if (resolved) {
            if (cachedFailure != null) {
                throw cachedFailure;
            }
            return;
        }
        resolved = true;
        try {
            Class<?> type = Class.forName(BRIDGE_CLASS, true, McpMod.class.getClassLoader());
            cachedListBindings = type.getMethod(METHOD_LIST_BINDINGS, String.class);
            cachedJobStatus = type.getMethod(METHOD_JOB_STATUS, String.class, String.class);
            cachedJobCancel = type.getMethod(METHOD_JOB_CANCEL, String.class, String.class);
            cachedJobList = type.getMethod(METHOD_JOB_LIST, String.class);
            cachedProbe = type.getMethod(
                METHOD_PROBE,
                String.class,
                String.class,
                int.class,
                int.class,
                int.class,
                int.class,
                String.class);
            cachedListItems = type.getMethod(
                METHOD_LIST_ITEMS,
                String.class,
                String.class,
                String.class,
                boolean.class,
                boolean.class,
                int.class,
                int.class);
            cachedClean = type.getMethod(
                METHOD_CLEAN,
                String.class,
                String.class,
                String.class,
                String.class,
                int.class,
                long.class,
                long.class,
                int.class);
            cachedSetCircuit = type.getMethod(METHOD_SET_CIRCUIT, String.class, String.class, int.class);
            cachedCollect = type.getMethod(
                METHOD_COLLECT,
                String.class,
                String.class,
                String.class,
                String.class,
                String.class,
                int.class,
                int.class);
            cachedFindItems = type.getMethod(
                METHOD_FIND_ITEMS,
                String.class,
                String.class,
                int.class,
                String.class,
                String.class,
                String.class,
                boolean.class,
                boolean.class,
                int.class,
                int.class,
                int.class);
            LOG.info("内核桥已找到。");
        } catch (ClassNotFoundException e) {
            cachedFailure = new ToolExecutionException("kernel_absent", "kernel mod is not installed");
        } catch (NoSuchMethodException e) {
            cachedFailure = new ToolExecutionException("bridge_mismatch", "kernel bridge signature mismatch");
        } catch (LinkageError e) {
            cachedFailure = new ToolExecutionException("bridge_mismatch", "kernel bridge linkage error");
        }
        if (cachedFailure != null) {
            throw cachedFailure;
        }
    }

    /** 统一调用并转异常。 */
    private static String invoke(Method method, Object... args) throws ToolExecutionException {
        try {
            Object result = method.invoke(null, args);
            if (!(result instanceof String)) {
                throw new ToolExecutionException("bridge_mismatch", "kernel bridge returned a non-string value");
            }
            return (String) result;
        } catch (InvocationTargetException e) {
            throw new ToolExecutionException("internal_error", "kernel bridge threw: " + e.getCause());
        } catch (IllegalAccessException e) {
            throw new ToolExecutionException("bridge_mismatch", "cannot access kernel bridge");
        }
    }

    /** 递归把 JSON 元素转成普通容器，数字尽量收成整数。 */
    private static Object convert(JsonElement element) {
        // JSON null 要转成 Java null，不能当原始类型取——内核的「确实没有」全靠它表达。
        if (element == null || element.isJsonNull()) {
            return null;
        }
        if (element.isJsonObject()) {
            Map<String, Object> map = new LinkedHashMap<>();
            JsonObject object = element.getAsJsonObject();
            for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
                map.put(entry.getKey(), convert(entry.getValue()));
            }
            return map;
        }
        if (element.isJsonArray()) {
            List<Object> list = new ArrayList<>();
            for (JsonElement item : element.getAsJsonArray()) {
                list.add(convert(item));
            }
            return list;
        }
        JsonPrimitive primitive = element.getAsJsonPrimitive();
        if (primitive.isBoolean()) {
            return primitive.getAsBoolean();
        }
        if (primitive.isNumber()) {
            double value = primitive.getAsDouble();
            if (value == Math.rint(value)) {
                // 整数一律按 long 取回：AE 单种数量可能远超 int，先转 double 会丢精度。
                try {
                    long exact = primitive.getAsLong();
                    if (exact >= Integer.MIN_VALUE && exact <= Integer.MAX_VALUE) {
                        return (int) exact;
                    }
                    return exact;
                } catch (NumberFormatException ignored) {
                    // 科学计数法之外的非整数形式，退回 double。
                }
            }
            return value;
        }
        return primitive.getAsString();
    }
}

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

    /** 方块探读方法名。 */
    private static final String METHOD_PROBE = "probeBlock";

    /** 绑定表查询方法名。 */
    private static final String METHOD_BINDINGS = "listBindings";

    private static final Logger LOG = LogManager.getLogger("gtnh_shell_mcp");

    /** 解析结果缓存。 */
    private static Method cachedProbe;

    private static Method cachedBindings;

    private static ToolExecutionException cachedFailure;

    private static boolean resolved;

    private KernelClient() {}

    /**
     * 调内核探读一个方块。
     *
     * @param dim 维度 id
     * @param x   方块坐标
     * @param y   方块坐标
     * @param z   方块坐标
     * @return 内核返回的 JSON 文本
     * @throws ToolExecutionException 桥不可用或内核抛异常
     */
    public static String probeBlock(int dim, int x, int y, int z) throws ToolExecutionException {
        return invoke(cachedProbe(), dim, x, y, z);
    }

    /**
     * 调内核列出控制台与绑定。
     *
     * @param dim 维度 id
     * @return 内核返回的 JSON 文本
     * @throws ToolExecutionException 桥不可用或内核抛异常
     */
    public static String listBindings(int dim) throws ToolExecutionException {
        return invoke(cachedBindings(), dim);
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
            || "busy".equals(code)
            || "timeout".equals(code)
            || "server_stopped".equals(code)
            || "internal_error".equals(code);
    }

    /** 取方块探读方法，必要时先解析。 */
    private static Method cachedProbe() throws ToolExecutionException {
        resolve();
        return cachedProbe;
    }

    /** 取绑定表查询方法，必要时先解析。 */
    private static Method cachedBindings() throws ToolExecutionException {
        resolve();
        if (cachedBindings == null) {
            throw new ToolExecutionException("bridge_mismatch", "kernel bridge has no listBindings");
        }
        return cachedBindings;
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
            cachedProbe = type.getMethod(METHOD_PROBE, int.class, int.class, int.class, int.class);
            cachedBindings = type.getMethod(METHOD_BINDINGS, String.class);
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
            if (value == Math.rint(value) && Math.abs(value) < 2_000_000_000D) {
                return (int) value;
            }
            return value;
        }
        return primitive.getAsString();
    }
}

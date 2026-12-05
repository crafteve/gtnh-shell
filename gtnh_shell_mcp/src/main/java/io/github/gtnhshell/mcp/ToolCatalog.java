package io.github.gtnhshell.mcp;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import io.github.gtnhshell.mcp.protocol.ToolDefinition;
import io.github.gtnhshell.mcp.protocol.ToolExecutor;

/**
 * 工具目录：验证期只有一个打招呼工具，不碰游戏。
 */
public final class ToolCatalog {

    /** 工具名。 */
    public static final String HELLO_TOOL = "hello";

    /** 工具类不实例化。 */
    private ToolCatalog() {}

    /**
     * 取全部工具定义。
     *
     * @return 工具定义。
     */
    public static List<ToolDefinition> tools() {
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        schema.put("properties", Collections.emptyMap());
        schema.put("additionalProperties", false);
        List<ToolDefinition> result = new ArrayList<>();
        result.add(new ToolDefinition(HELLO_TOOL, "Connectivity check. Always returns hello. Read-only.", schema));
        return result;
    }

    /**
     * 取工具执行器：固定返回问候，不读游戏。
     *
     * @return 工具执行器。
     */
    public static ToolExecutor executor() {
        return (name, arguments) -> {
            if (!HELLO_TOOL.equals(name)) {
                throw new IllegalArgumentException("Unknown tool: " + name);
            }
            return Collections.singletonMap("message", "hello");
        };
    }
}

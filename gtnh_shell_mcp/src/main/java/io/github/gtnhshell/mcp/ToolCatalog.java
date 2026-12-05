package io.github.gtnhshell.mcp;

import static io.github.gtnhshell.mcp.game.Values.map;

import java.util.ArrayList;
import java.util.List;

import io.github.gtnhshell.mcp.protocol.ToolDefinition;

/**
 * 工具目录：先只放联调用的状态查询，NEI 系列后面搬。
 */
public final class ToolCatalog {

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
                "get_context",
                "Read current game session, player, dimension and available capabilities. Read-only.",
                map("type", "object", "properties", map(), "additionalProperties", false)));
        return result;
    }
}

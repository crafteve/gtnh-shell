package io.github.gtnhshell.mcp.protocol;

import java.util.Map;

/**
 * 在有界 MCP 工作线程上运行，绝不在游戏线程上运行。实现必须把游戏读取排进对应的游戏线程，
 * 尊重中断与截止时间，返回脱离游戏对象的 JSON 数据。
 */
@FunctionalInterface
public interface ToolExecutor {

    /**
     * 执行工具。
     *
     * @param name      工具名。
     * @param arguments 入参。
     * @return 结果。
     * @throws Exception 执行失败。
     */
    Map<String, Object> execute(String name, Map<String, Object> arguments) throws Exception;
}

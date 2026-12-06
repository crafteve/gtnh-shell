package io.github.gtnhshell.kernel.execution;

import io.github.gtnhshell.kernel.execution.operator.ListBindingsOperator;

/**
 * 操作码到操作器的唯一映射。
 *
 * <p>
 * 加新工具时这里必须加一行；用分支而不是可注册的表，是为了让「工具表里有、工厂里忘了」
 * 变成一眼可见的漏洞。
 */
public final class OperatorFactory {

    private OperatorFactory() {}

    /**
     * 按操作码造一个操作器。
     *
     * @param op        操作码
     * @param consoleId 控制台令牌
     * @return 操作器；不是「要入队」的操作码时为 null
     */
    public static Operator create(int op, String consoleId) {
        switch (op) {
            case OpCode.LIST_BINDINGS:
                return new ListBindingsOperator(consoleId);
            default:
                return null;
        }
    }
}

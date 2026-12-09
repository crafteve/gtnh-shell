package io.github.gtnhshell.kernel.execution;

import com.google.gson.JsonObject;

import io.github.gtnhshell.kernel.execution.operator.CleanOperator;
import io.github.gtnhshell.kernel.execution.operator.CollectOperator;
import io.github.gtnhshell.kernel.execution.operator.FindItemsOperator;
import io.github.gtnhshell.kernel.execution.operator.ListBindingsOperator;
import io.github.gtnhshell.kernel.execution.operator.ListItemsOperator;
import io.github.gtnhshell.kernel.execution.operator.MoveOperator;
import io.github.gtnhshell.kernel.execution.operator.ProbeOperator;
import io.github.gtnhshell.kernel.execution.operator.SetCircuitOperator;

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
     * @param args      请求参数，供需要参数的操作用
     * @return 操作器；不是「要入队」的操作码或参数不全时为 null
     */
    public static Operator create(int op, String consoleId, JsonObject args) {
        switch (op) {
            case OpCode.LIST_BINDINGS:
                return new ListBindingsOperator(consoleId);
            case OpCode.PROBE:
                return ProbeOperator.of(consoleId, args);
            case OpCode.LIST_ITEMS:
                return ListItemsOperator.of(consoleId, args);
            case OpCode.FIND_ITEMS:
                return FindItemsOperator.of(consoleId, args);
            case OpCode.MOVE:
                return MoveOperator.of(consoleId, args);
            case OpCode.CLEAN:
                return CleanOperator.of(consoleId, args);
            case OpCode.SET_CIRCUIT:
                return SetCircuitOperator.of(consoleId, args);
            case OpCode.COLLECT:
                return CollectOperator.of(consoleId, args);
            default:
                return null;
        }
    }
}

package io.github.gtnhshell.kernel.execution.operator;

import com.google.gson.JsonObject;

import io.github.gtnhshell.kernel.console.ConsoleRegistry;
import io.github.gtnhshell.kernel.console.TileConsole;
import io.github.gtnhshell.kernel.transfer.CircuitJson;
import io.github.gtnhshell.kernel.transfer.CircuitResult;
import io.github.gtnhshell.kernel.transfer.CircuitStep;

/**
 * 配电路：把一台 GT 机器的虚拟电路板槽统一设成同一号，或清空。
 *
 * <p>
 * 一次做完，不跨 tick；失败即停、不回滚已写的槽。只碰 {@code getCircuitSlot()} 那一格，
 * 真实物品与普通槽位不归这里管。
 */
public final class SetCircuitOperator extends BaseOperator {

    /** 允许的电路号上限。 */
    private static final int MAX_CIRCUIT = 24;

    /** 控制台令牌。 */
    private final String consoleId;

    /** 请求参数。 */
    private final JsonObject args;

    private SetCircuitOperator(String consoleId, JsonObject args) {
        this.consoleId = consoleId;
        this.args = args;
    }

    /**
     * 按参数造一个操作器。
     *
     * @param consoleId 控制台令牌
     * @param args      请求参数
     * @return 操作器；参数对象为空时为 null
     */
    public static SetCircuitOperator of(String consoleId, JsonObject args) {
        return args == null ? null : new SetCircuitOperator(consoleId, args);
    }

    @Override
    public Outcome step() {
        TileConsole console = ConsoleRegistry.find(consoleId);
        if (console == null) {
            return failed("console_not_loaded");
        }
        Args values = Args.of(args);
        String target = values.stringOrNull("target");
        Long circuitValue = values.longValue("circuit");
        if (Args.isEmpty(target) || circuitValue == null) {
            return failed("bad_argument");
        }
        int circuit = (int) Math.max(Integer.MIN_VALUE, Math.min(Integer.MAX_VALUE, circuitValue));
        if (circuit < 0 || circuit > MAX_CIRCUIT) {
            return failed("bad_circuit");
        }
        CircuitResult result = CircuitStep.run(console, target, circuit);
        if (!result.ok()) {
            return failed(
                result.failureCode(),
                CircuitJson.failure(result)
                    .toString());
        }
        return done(
            CircuitJson.success(result)
                .toString());
    }
}

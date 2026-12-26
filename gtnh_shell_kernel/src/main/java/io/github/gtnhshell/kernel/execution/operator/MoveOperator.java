package io.github.gtnhshell.kernel.execution.operator;

import java.util.List;

import com.google.gson.JsonObject;

import io.github.gtnhshell.kernel.console.ConsoleRegistry;
import io.github.gtnhshell.kernel.console.TileConsole;
import io.github.gtnhshell.kernel.identity.HatchColors;
import io.github.gtnhshell.kernel.transfer.HatchColor;
import io.github.gtnhshell.kernel.transfer.MoveJson;
import io.github.gtnhshell.kernel.transfer.MoveRequest;
import io.github.gtnhshell.kernel.transfer.MoveStep;
import io.github.gtnhshell.kernel.transfer.MoveStepResult;

/**
 * 搬东西：把一种物品或流体从来源搬到目标，一次调用一个 tick 内做完。
 *
 * <p>
 * 不做面校验、不做配方过滤、不等待、不预览：能搬就搬完，搬不动就报错返回，现场保持原样。
 *
 * <p>
 * 单 tick 不等于不会丢回执，所以结果照样进工单结果表；调用方重试之前应当先查 {@code job_status}，
 * 否则可能搬两次。
 */
public final class MoveOperator extends BaseOperator {

    /** 清单默认返回条数。 */
    private static final int DEFAULT_STEPS = 20;

    /** 清单返回条数上限。 */
    private static final int MAX_STEPS = 200;

    /** ME 网络的保留 id。 */
    private static final String AE = "ae";

    /** 控制台令牌。 */
    private final String consoleId;

    /** 请求参数。 */
    private final JsonObject args;

    private MoveOperator(String consoleId, JsonObject args) {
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
    public static MoveOperator of(String consoleId, JsonObject args) {
        return args == null ? null : new MoveOperator(consoleId, args);
    }

    @Override
    public Outcome step() {
        TileConsole console = ConsoleRegistry.find(consoleId);
        if (console == null) {
            return fail("console_not_loaded", 0L, 0L, 0L);
        }
        Args values = Args.of(args);
        String fromId = values.stringOrNull("from");
        String toId = values.stringOrNull("to");
        String itemId = values.stringOrNull("item");
        Long count = values.longValue("count");
        if (Args.isEmpty(fromId) || Args.isEmpty(toId) || Args.isEmpty(itemId) || count == null || count <= 0L) {
            return fail("bad_argument", count == null ? 0L : count, 0L, 0L);
        }
        boolean fluid = itemId.startsWith("fluid:");
        if (!fluid && !itemId.startsWith("item:")) {
            return fail("bad_item", count, 0L, 0L);
        }
        ColorArg colorArg = readColor(args);
        if (!colorArg.valid()) {
            return fail("bad_argument", count, 0L, 0L);
        }
        String toColor = colorArg.value();
        if (fromId.equals(toId)) {
            String fromSlot = values.stringOrNull("fromSlot");
            String toSlot = values.stringOrNull("toSlot");
            if (Args.isEmpty(fromSlot) || Args.isEmpty(toSlot) || fromSlot.equals(toSlot)) {
                return fail("same_endpoint", count, 0L, 0L);
            }
        }
        String fromSlot = values.stringOrNull("fromSlot");
        String toSlot = values.stringOrNull("toSlot");
        String fromHatch = values.stringOrNull("fromHatch");
        String toHatch = values.stringOrNull("toHatch");
        if (fluid) {
            // 流体按仓寻址：GT 里一个仓就是一个罐，没有「第几个罐」这回事。
            if (!Args.isEmpty(fromSlot) || !Args.isEmpty(toSlot)) {
                return fail("bad_argument", count, 0L, 0L);
            }
        } else if (!Args.isEmpty(fromHatch) || !Args.isEmpty(toHatch)) {
            return fail("bad_argument", count, 0L, 0L);
        }
        String fromKey = fluid ? fromHatch : fromSlot;
        String toKey = fluid ? toHatch : toSlot;
        if ((AE.equals(fromId) && !Args.isEmpty(fromKey)) || (AE.equals(toId) && !Args.isEmpty(toKey))) {
            return fail("bad_slot", count, 0L, 0L);
        }
        int maxStack = 64;
        if (!fluid) {
            Integer resolved = MoveStep.maxStackOf(itemId);
            if (resolved == null) {
                return fail("bad_item", count, 0L, 0L);
            }
            maxStack = resolved;
        }

        MoveRequest request = new MoveRequest(
            itemId,
            fluid,
            count,
            values.stringOrNull("nbt"),
            fromId,
            toId,
            fromKey,
            toKey,
            stepsLimit(values),
            maxStack,
            toColor);
        MoveStepResult step = MoveStep.run(console, request);
        if (!step.ok()) {
            return fail(
                step.failureCode(),
                count,
                step.available(),
                step.capacity(),
                step.moved(),
                step.sourceLeft(),
                step.hatchColors());
        }
        payload = MoveJson
            .success(
                request,
                step.executed(),
                step.fromView(),
                step.toView(),
                MoveStep.itemName(step.fromView(), request))
            .toString();
        return Outcome.DONE;
    }

    /** 记一个失败结果。 */
    private Outcome fail(String code, long requested, long available, long capacity) {
        return fail(code, requested, available, capacity, 0L, 0L);
    }

    /** 记一个失败结果，带上已搬运量。 */
    private Outcome fail(String code, long requested, long available, long capacity, long moved, long sourceLeft) {
        return fail(code, requested, available, capacity, moved, sourceLeft, List.of());
    }

    /** 记一个失败结果，带上颜色冲突的可选仓与颜色。 */
    private Outcome fail(String code, long requested, long available, long capacity, long moved, long sourceLeft,
        List<HatchColor> hatchColors) {
        failureCode = code;
        payload = MoveJson.failure(code, requested, available, capacity, moved, sourceLeft, hatchColors)
            .toString();
        return Outcome.FAILED;
    }

    /** 清单条数，缺省 20，上限 200。 */
    private int stepsLimit(Args values) {
        Long value = values.longValue("steps");
        if (value == null) {
            return DEFAULT_STEPS;
        }
        return (int) Math.max(0L, Math.min(MAX_STEPS, value));
    }

    /**
     * 读目标颜色参数：缺失或 JSON null 表示未传；显式空串与非法名称都不合法。
     *
     * @param args 请求参数
     * @return 解析结果
     */
    static ColorArg readColor(JsonObject args) {
        if (!args.has("toColor") || args.get("toColor")
            .isJsonNull()) {
            return new ColorArg(null, true);
        }
        String parsed;
        try {
            parsed = args.get("toColor")
                .getAsString();
        } catch (RuntimeException e) {
            return new ColorArg(null, false);
        }
        if (!HatchColors.valid(parsed)) {
            return new ColorArg(null, false);
        }
        return new ColorArg(parsed, true);
    }

    /**
     * 目标颜色参数的解析结果。
     *
     * @param value 规范颜色名；未传时为 null
     * @param valid 是否合法；未传也是合法
     */
    record ColorArg(String value, boolean valid) {}
}

package io.github.gtnhshell.kernel.execution.operator;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import com.google.gson.JsonObject;

import io.github.gtnhshell.kernel.console.ConsoleRegistry;
import io.github.gtnhshell.kernel.console.TileConsole;
import io.github.gtnhshell.kernel.execution.Operator;
import io.github.gtnhshell.kernel.transfer.EndpointView;
import io.github.gtnhshell.kernel.transfer.Endpoints;
import io.github.gtnhshell.kernel.transfer.IEndpoint;
import io.github.gtnhshell.kernel.transfer.MoveExecutor;
import io.github.gtnhshell.kernel.transfer.MoveJson;
import io.github.gtnhshell.kernel.transfer.MovePlan;
import io.github.gtnhshell.kernel.transfer.MovePlanner;
import io.github.gtnhshell.kernel.transfer.MoveRequest;
import io.github.gtnhshell.kernel.transfer.MoveResult;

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
public final class MoveOperator implements Operator {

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

    /** 结果文本。 */
    private String payload;

    /** 失败码。 */
    private String failureCode;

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
        String fromId = string("from");
        String toId = string("to");
        String itemId = string("item");
        Long count = integer("count");
        if (isEmpty(fromId) || isEmpty(toId) || isEmpty(itemId) || count == null || count <= 0L) {
            return fail("bad_argument", count == null ? 0L : count, 0L, 0L);
        }
        boolean fluid = itemId.startsWith("fluid:");
        if (!fluid && !itemId.startsWith("item:")) {
            return fail("bad_item", count, 0L, 0L);
        }
        if (fromId.equals(toId)) {
            String fromSlot = string("fromSlot");
            String toSlot = string("toSlot");
            if (isEmpty(fromSlot) || isEmpty(toSlot) || fromSlot.equals(toSlot)) {
                return fail("same_endpoint", count, 0L, 0L);
            }
        }
        String fromSlot = string("fromSlot");
        String toSlot = string("toSlot");
        String fromTank = string("fromTank");
        String toTank = string("toTank");
        if (fluid) {
            if (!isEmpty(fromSlot) || !isEmpty(toSlot)) {
                return fail("bad_argument", count, 0L, 0L);
            }
            if (!isEmpty(fromTank) || !isEmpty(toTank)) {
                // 流体端点整端聚合：GT 的灌装接口不暴露罐下标，按罐指定没法兑现。
                return fail("bad_argument", count, 0L, 0L);
            }
        } else if (!isEmpty(fromTank) || !isEmpty(toTank)) {
            return fail("bad_argument", count, 0L, 0L);
        }
        if ((AE.equals(fromId) && !isEmpty(fromSlot)) || (AE.equals(toId) && !isEmpty(toSlot))) {
            return fail("bad_slot", count, 0L, 0L);
        }
        int maxStack = 64;
        if (!fluid) {
            ItemStack sample = stackOf(itemId);
            if (sample == null) {
                return fail("bad_item", count, 0L, 0L);
            }
            maxStack = Math.max(1, sample.getMaxStackSize());
        }
        IEndpoint from = Endpoints.of(fromId, console);
        IEndpoint to = Endpoints.of(toId, console);
        if (from == null || to == null) {
            return fail("bad_target", count, 0L, 0L);
        }

        MoveRequest request = new MoveRequest(
            itemId,
            fluid,
            count,
            string("nbt"),
            fromId,
            toId,
            fluid ? null : fromSlot,
            fluid ? null : toSlot,
            stepsLimit(),
            maxStack);
        EndpointView fromView = from.view(request, false);
        EndpointView toView = to.view(request, true);
        if (!isEmpty(fromSlot) && !hasPosition(fromView, fromSlot)) {
            return fail("bad_slot", count, 0L, 0L);
        }
        if (!isEmpty(toSlot) && !hasPosition(toView, toSlot)) {
            return fail("bad_slot", count, 0L, 0L);
        }
        fromView = MovePlanner.restrict(fromView, request.fromKey());
        toView = MovePlanner.restrict(toView, request.toKey());

        MovePlan plan = MovePlanner.plan(fromView, toView, request);
        if (!plan.ok()) {
            return fail(plan.failureCode(), count, plan.available(), plan.capacity());
        }
        MoveResult result = MoveExecutor.run(plan, request, from, to);
        if (result.failureCode() != null) {
            return fail(result.failureCode(), count, plan.available(), plan.capacity());
        }
        payload = MoveJson.success(request, result, fromView, toView, itemName(fromView, request))
            .toString();
        return Outcome.DONE;
    }

    @Override
    public String payloadJson() {
        return payload;
    }

    @Override
    public String failureCode() {
        return failureCode;
    }

    /** 记一个失败结果。 */
    private Outcome fail(String code, long requested, long available, long capacity) {
        failureCode = code;
        payload = MoveJson.failure(code, requested, available, capacity)
            .toString();
        return Outcome.FAILED;
    }

    /** 视图里有没有这个位置键。 */
    private static boolean hasPosition(EndpointView view, String key) {
        for (EndpointView.Position position : view.positions()) {
            if (position.key()
                .equals(key)) {
                return true;
            }
        }
        return false;
    }

    /** 取物品显示名；找不到时返回 null。 */
    private static String itemName(EndpointView view, MoveRequest request) {
        for (EndpointView.Position position : view.positions()) {
            if (position.content() == null) {
                continue;
            }
            String name = position.content()
                .itemId() != null ? position.content()
                    .itemName()
                    : position.content()
                        .fluidName();
            if (name != null && !name.isEmpty()) {
                return name;
            }
        }
        return null;
    }

    /** 由契约 id 造一个示范栈，只为了拿最大叠数。 */
    private static ItemStack stackOf(String itemId) {
        if (itemId == null || !itemId.startsWith("item:")) {
            return null;
        }
        String rest = itemId.substring("item:".length());
        int colon = rest.lastIndexOf(':');
        if (colon <= 0) {
            return null;
        }
        String registry = rest.substring(0, colon);
        int meta;
        try {
            meta = Integer.parseInt(rest.substring(colon + 1));
        } catch (RuntimeException e) {
            return null;
        }
        Object item = Item.itemRegistry.getObject(registry);
        if (!(item instanceof Item)) {
            return null;
        }
        return new ItemStack((Item) item, 1, meta);
    }

    /** 清单条数，缺省 20，上限 200。 */
    private int stepsLimit() {
        Long value = integer("steps");
        if (value == null) {
            return DEFAULT_STEPS;
        }
        return (int) Math.max(0L, Math.min(MAX_STEPS, value));
    }

    /** 取字符串参数，空串当没有。 */
    private String string(String key) {
        try {
            if (!args.has(key) || args.get(key)
                .isJsonNull()) {
                return null;
            }
            String value = args.get(key)
                .getAsString();
            return value == null || value.isEmpty() ? null : value;
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** 取整数参数。 */
    private Long integer(String key) {
        try {
            if (!args.has(key) || args.get(key)
                .isJsonNull()) {
                return null;
            }
            return args.get(key)
                .getAsLong();
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** 空串判断。 */
    private static boolean isEmpty(String value) {
        return value == null || value.isEmpty();
    }
}

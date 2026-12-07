package io.github.gtnhshell.kernel.transfer;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 搬运的算法本体：从两端的纯数据视图算出能搬多少、每一份怎么配。
 *
 * <p>
 * 纯函数，不碰世界也不碰游戏对象，可直接单测。严格模式在这里落地：算不够就返回失败的计划，
 * 不产生任何步骤。
 *
 * <p>
 * 配对顺序写死，保证可预测：来源按位置键升序；目标先填已经装着同种东西的位置，再填空位，
 * 各自按位置键升序。
 */
public final class MovePlanner {

    /** 一次步骤最多搬的物品件数：一个物品栈的常见上限。 */
    private static final int ITEM_STEP_MAX = 64;

    private MovePlanner() {}

    /**
     * 算一份计划。
     *
     * @param from    来源视图
     * @param to      目标视图
     * @param request 请求
     * @return 计划；算不够时是失败的计划
     */
    public static MovePlan plan(EndpointView from, EndpointView to, MoveRequest request) {
        if (!from.loaded()) {
            return MovePlan.fail(request, 0L, 0L, from.failureCode());
        }
        if (!to.loaded()) {
            return MovePlan.fail(request, 0L, 0L, to.failureCode());
        }
        long available = sum(from.positions(), request.fluid(), true);
        long capacity = sum(to.positions(), request.fluid(), false);
        if (available <= 0L) {
            return MovePlan.fail(request, available, capacity, "source_short");
        }
        if (capacity <= 0L) {
            return MovePlan.fail(request, available, capacity, emptyTargetCode(to, request));
        }
        long willMove = Math.min(request.count(), Math.min(available, capacity));
        if (willMove < request.count()) {
            String code = available < request.count() ? "source_short" : "dest_full";
            return MovePlan.fail(request, available, capacity, code);
        }
        List<MovePlan.Step> steps = pair(from, to, request, willMove);
        return MovePlan.ok(request, available, capacity, willMove, steps);
    }

    /**
     * 把视图限制在一个位置键上。
     *
     * <p>
     * 调用方显式指定了槽位时用它收窄候选，收窄之后照常走同一套算法——不另开分支，避免
     * 「指定槽位」与「自动挑槽位」出现两套口径。
     *
     * @param view 原视图
     * @param key  位置键；为空表示不限制
     * @return 收窄后的视图
     */
    public static EndpointView restrict(EndpointView view, String key) {
        if (key == null || key.isEmpty()) {
            return view;
        }
        List<EndpointView.Position> kept = new ArrayList<>();
        for (EndpointView.Position position : view.positions()) {
            if (position.key()
                .equals(key)) {
                kept.add(position);
            }
        }
        return new EndpointView(view.id(), view.name(), view.loaded(), view.failureCode(), kept);
    }

    /** 求和：物品看现存量，目标看容量。 */
    private static long sum(List<EndpointView.Position> positions, boolean fluid, boolean existing) {
        long total = 0L;
        for (EndpointView.Position position : positions) {
            if (position.fluid() != fluid) {
                continue;
            }
            total += existing ? position.existing() : position.capacity();
        }
        return total;
    }

    /** 目标一个位置都放不下时，区分「没位置可放」与「装满了 / 装了别的液体」。 */
    private static String emptyTargetCode(EndpointView to, MoveRequest request) {
        boolean anyPosition = false;
        boolean anyForeign = false;
        for (EndpointView.Position position : to.positions()) {
            if (position.fluid() != request.fluid()) {
                continue;
            }
            anyPosition = true;
            if (position.content() != null) {
                anyForeign = true;
            }
        }
        if (!anyPosition) {
            return "dest_rejected";
        }
        return anyForeign && request.fluid() ? "fluid_mismatch" : "dest_full";
    }

    /** 排清单。 */
    private static List<MovePlan.Step> pair(EndpointView from, EndpointView to, MoveRequest request, long willMove) {
        List<EndpointView.Position> sources = new ArrayList<>();
        for (EndpointView.Position position : from.positions()) {
            if (position.fluid() == request.fluid() && position.existing() > 0L) {
                sources.add(position);
            }
        }
        sources.sort(Comparator.comparing(EndpointView.Position::key));

        List<EndpointView.Position> targets = new ArrayList<>();
        for (EndpointView.Position position : to.positions()) {
            if (position.fluid() == request.fluid() && position.capacity() > 0L) {
                targets.add(position);
            }
        }
        targets.sort(
            Comparator.comparingInt((EndpointView.Position position) -> position.content() == null ? 1 : 0)
                .thenComparing(EndpointView.Position::key));

        long[] remaining = new long[targets.size()];
        for (int index = 0; index < targets.size(); index++) {
            remaining[index] = targets.get(index)
                .capacity();
        }

        long perStep = request.fluid() ? Long.MAX_VALUE : Math.max(1, Math.min(ITEM_STEP_MAX, request.maxStack()));
        long pending = willMove;
        List<MovePlan.Step> steps = new ArrayList<>();
        for (EndpointView.Position source : sources) {
            long sourceLeft = source.existing();
            while (sourceLeft > 0L && pending > 0L) {
                int target = nextTarget(remaining);
                if (target < 0) {
                    return steps;
                }
                long amount = Math.min(Math.min(sourceLeft, remaining[target]), Math.min(pending, perStep));
                if (amount <= 0L) {
                    return steps;
                }
                remaining[target] -= amount;
                sourceLeft -= amount;
                pending -= amount;
                steps.add(
                    new MovePlan.Step(
                        source.key(),
                        targets.get(target)
                            .key(),
                        amount,
                        source.content() == null ? null
                            : source.content()
                                .nbt()));
            }
            if (pending <= 0L) {
                break;
            }
        }
        return steps;
    }

    /** 找下一个还有容量的目标。 */
    private static int nextTarget(long[] remaining) {
        for (int index = 0; index < remaining.length; index++) {
            if (remaining[index] > 0L) {
                return index;
            }
        }
        return -1;
    }
}

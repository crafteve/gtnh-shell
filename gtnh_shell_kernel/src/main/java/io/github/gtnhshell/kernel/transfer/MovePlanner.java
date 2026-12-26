package io.github.gtnhshell.kernel.transfer;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import io.github.gtnhshell.kernel.identity.HatchColors;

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
        if (request.toColor() != null && !HatchColors.valid(request.toColor())) {
            return MovePlan.fail(request, 0L, 0L, "bad_argument");
        }
        if (request.toColor() != null && !to.multiblock()) {
            return MovePlan.fail(request, 0L, 0L, "bad_argument");
        }
        long available = sum(from.positions(), request.fluid(), true);
        List<EndpointView.Position> allowedPositions = new ArrayList<>();
        List<EndpointView.Position> rejectedPositions = new ArrayList<>();
        for (EndpointView.Position position : channelPositions(to.positions(), request.fluid())) {
            if (accepts(to, position, request)) {
                allowedPositions.add(position);
            } else {
                rejectedPositions.add(position);
            }
        }
        if (!rejectedPositions.isEmpty() && allowedPositions.isEmpty()) {
            return MovePlan.fail(request, available, 0L, "color_conflict", colorOptions(rejectedPositions));
        }
        long capacity = sum(allowedPositions, request.fluid(), false);
        if (available <= 0L) {
            return MovePlan.fail(request, available, capacity, "source_short");
        }
        if (capacity <= 0L) {
            return MovePlan.fail(request, available, capacity, emptyTargetCode(allowedPositions, request));
        }
        long willMove = Math.min(request.count(), Math.min(available, capacity));
        if (willMove < request.count()) {
            String code = available < request.count() ? "source_short" : "dest_full";
            return MovePlan.fail(request, available, capacity, code);
        }
        List<MovePlan.Step> steps = pair(from.positions(), allowedPositions, request, willMove);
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
        return new EndpointView(view.id(), view.name(), view.loaded(), view.failureCode(), view.multiblock(), kept);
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

    /** 指定通道的全部位置。 */
    private static List<EndpointView.Position> channelPositions(List<EndpointView.Position> positions, boolean fluid) {
        List<EndpointView.Position> selected = new ArrayList<>();
        for (EndpointView.Position position : positions) {
            if (position.fluid() == fluid) {
                selected.add(position);
            }
        }
        return selected;
    }

    /**
     * 一个目标位置是否符合本次染色条件。
     *
     * <p>
     * 只有多方块仓参与匹配；显式仓槽指请求的 {@code toKey} 正好钉在该位置上。
     *
     * @param to       目标视图
     * @param position 目标位置
     * @param request  请求
     * @return 可以投放时为 true
     */
    static boolean accepts(EndpointView to, EndpointView.Position position, MoveRequest request) {
        if (!to.multiblock()) {
            return true;
        }
        String key = request.toKey();
        boolean explicit = key != null && !key.isEmpty() && key.equals(position.key());
        return HatchColors.matches(position.color(), explicit, request.toColor());
    }

    /**
     * 把被颜色挡下的位置按仓去重，保留首次出现的顺序。
     *
     * @param rejected 被挡下的位置
     * @return 可选的仓与颜色
     */
    static List<HatchColor> colorOptions(List<EndpointView.Position> rejected) {
        Map<String, String> byHatch = new LinkedHashMap<>();
        for (EndpointView.Position position : rejected) {
            String hatch = hatchOf(position.key());
            if (!byHatch.containsKey(hatch)) {
                byHatch.put(hatch, position.color());
            }
        }
        List<HatchColor> options = new ArrayList<>();
        for (Map.Entry<String, String> entry : byHatch.entrySet()) {
            options.add(new HatchColor(entry.getKey(), entry.getValue()));
        }
        return options;
    }

    /**
     * 指定通道里所有不满足染色条件的位置，按仓去重成候选。
     *
     * @param to      目标视图
     * @param request 请求
     * @return 候选；没有冲突时为空
     */
    static List<HatchColor> rejectedColors(EndpointView to, MoveRequest request) {
        if (!to.multiblock()) {
            return List.of();
        }
        List<EndpointView.Position> rejected = new ArrayList<>();
        for (EndpointView.Position position : channelPositions(to.positions(), request.fluid())) {
            if (!accepts(to, position, request)) {
                rejected.add(position);
            }
        }
        return colorOptions(rejected);
    }

    /** 从位置键取所属仓 id；物品位置带槽号后缀。 */
    private static String hatchOf(String key) {
        int colon = key.indexOf(':');
        return colon > 0 ? key.substring(0, colon) : key;
    }

    /** 目标一个位置都放不下时，区分「没位置可放」与「装满了 / 装了别的液体」。 */
    private static String emptyTargetCode(List<EndpointView.Position> positions, MoveRequest request) {
        boolean anyPosition = false;
        boolean anyForeign = false;
        for (EndpointView.Position position : positions) {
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
    private static List<MovePlan.Step> pair(List<EndpointView.Position> fromPositions,
        List<EndpointView.Position> toPositions, MoveRequest request, long willMove) {
        List<EndpointView.Position> sources = new ArrayList<>();
        for (EndpointView.Position position : fromPositions) {
            if (position.fluid() == request.fluid() && position.existing() > 0L) {
                sources.add(position);
            }
        }
        sources.sort(Comparator.comparing(EndpointView.Position::key));

        List<EndpointView.Position> targets = new ArrayList<>();
        for (EndpointView.Position position : toPositions) {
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

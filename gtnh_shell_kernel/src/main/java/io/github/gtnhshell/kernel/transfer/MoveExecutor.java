package io.github.gtnhshell.kernel.transfer;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;

/**
 * 照计划执行：先取后放，出意外就退货。
 *
 * <p>
 * 维护一本「手上账」：每取一笔加上、每放一笔扣掉。退货只处理账上剩下的部分，且只退回来处——
 * 同一个 tick 内刚腾出来的空间一定还在。
 *
 * <p>
 * 退货本身失败时不装作干净：错误码变成 {@code rollback_failed}，卡住的数量记在结果里。
 */
public final class MoveExecutor {

    private MoveExecutor() {}

    /**
     * 执行一份计划。
     *
     * @param plan    计划
     * @param request 请求
     * @param from    来源
     * @param to      目标
     * @return 执行结果
     */
    public static MoveResult run(MovePlan plan, MoveRequest request, IEndpoint from, IEndpoint to) {
        long moved = 0L;
        long leftover = 0L;
        String failure = null;
        List<HatchColor> hatchColors = List.of();
        boolean colorAware = request.toColor() != null || hasHatchTarget(plan);
        if (colorAware) {
            EndpointView fresh = to.view(request, true);
            Map<String, Long> required = new HashMap<>();
            for (MovePlan.Step step : plan.steps()) {
                if (!fresh.loaded()) {
                    failure = fresh.failureCode();
                    break;
                }
                if (fresh.multiblock()) {
                    EndpointView.Position target = positionOf(fresh, step.toKey(), request.fluid());
                    if (target == null || !MovePlanner.accepts(fresh, target, request)) {
                        failure = "color_conflict";
                        hatchColors = MovePlanner.rejectedColors(fresh, request);
                        break;
                    }
                    if (required.merge(step.toKey(), step.amount(), Long::sum) > target.capacity()) {
                        failure = "dest_full";
                        break;
                    }
                } else {
                    failure = request.toColor() != null ? "bad_argument" : "color_conflict";
                    break;
                }
            }
            if (failure != null) {
                return new MoveResult(plan, 0L, remaining(request, from), failure, 0L, hatchColors);
            }
        }
        for (MovePlan.Step step : plan.steps()) {
            if (request.fluid()) {
                FluidStack got = from.takeFluid(request, step.fromKey(), toInt(step.amount()));
                if (got == null || got.amount <= 0) {
                    failure = "source_short";
                    break;
                }
                int accepted = to.putFluid(step.toKey(), got);
                if (accepted < got.amount) {
                    int rest = got.amount - accepted;
                    int back = from.putFluid(step.fromKey(), new FluidStack(got.getFluid(), rest));
                    leftover += Math.max(0, rest - back);
                    failure = "dest_full";
                    break;
                }
                moved += accepted;
                continue;
            }
            ItemStack got = from.take(request, step.fromKey(), toInt(step.amount()));
            if (got == null || got.stackSize <= 0) {
                failure = "source_short";
                break;
            }
            int accepted = to.put(step.toKey(), got);
            if (accepted < got.stackSize) {
                ItemStack rest = got.copy();
                rest.stackSize = got.stackSize - accepted;
                int back = from.put(step.fromKey(), rest);
                leftover += Math.max(0, rest.stackSize - back);
                failure = "dest_rejected";
                break;
            }
            moved += accepted;
        }
        String code = leftover > 0L ? "rollback_failed" : failure;
        List<HatchColor> options = "color_conflict".equals(code) ? hatchColors : List.of();
        return new MoveResult(plan, moved, remaining(request, from), code, leftover, options);
    }

    /** 计划里有没有钉到多方块仓的步骤。 */
    private static boolean hasHatchTarget(MovePlan plan) {
        for (MovePlan.Step step : plan.steps()) {
            if (step.toKey() != null && step.toKey()
                .startsWith("h-")) {
                return true;
            }
        }
        return false;
    }

    /** 在最新视图里按位置键找回计划钉住的仓。 */
    private static EndpointView.Position positionOf(EndpointView view, String key, boolean fluid) {
        for (EndpointView.Position position : view.positions()) {
            if (position.fluid() == fluid && position.key()
                .equals(key)) {
                return position;
            }
        }
        return null;
    }

    /** 搬完之后重新读一遍来源，得到真实剩余量。 */
    private static long remaining(MoveRequest request, IEndpoint from) {
        EndpointView view = from.view(request, false);
        if (!view.loaded()) {
            return 0L;
        }
        long total = 0L;
        for (EndpointView.Position position : view.positions()) {
            if (position.fluid() == request.fluid()) {
                total += position.existing();
            }
        }
        return total;
    }

    /** 数量收敛到 int，防止单步超过接口上限。 */
    private static int toInt(long amount) {
        return (int) Math.min(Integer.MAX_VALUE, Math.max(1L, amount));
    }
}

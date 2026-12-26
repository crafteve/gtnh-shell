package io.github.gtnhshell.kernel.transfer;

import java.util.List;

/**
 * 一次搬运步骤的结果：计划、执行、视图与失败码。
 *
 * <p>
 * 搬运操作器与清场操作器共用这一结构。失败码是「没有完成」的唯一判据，
 * {@code plan} 为 null 表示连视图都没读完（端点不存在）。
 *
 * @param request     请求
 * @param plan        计划；端点不可用时为 null
 * @param executed    执行结果；计划失败或未执行时为 null
 * @param fromView    来源视图（已按位置键收窄）
 * @param toView      目标视图（已按位置键收窄）
 * @param failureCode 失败码；成功时为 null
 */
public record MoveStepResult(MoveRequest request, MovePlan plan, MoveResult executed, EndpointView fromView,
    EndpointView toView, String failureCode) {

    /**
     * 端点都没读出来时的失败结果。
     *
     * @param request 请求
     * @param code    失败码
     * @return 结果
     */
    public static MoveStepResult doomed(MoveRequest request, String code) {
        return new MoveStepResult(request, null, null, null, null, code);
    }

    /**
     * 计划失败的结果。
     *
     * @param request  请求
     * @param plan     失败的计划
     * @param fromView 来源视图
     * @param toView   目标视图
     * @return 结果
     */
    public static MoveStepResult planned(MoveRequest request, MovePlan plan, EndpointView fromView,
        EndpointView toView) {
        return new MoveStepResult(request, plan, null, fromView, toView, plan.failureCode());
    }

    /**
     * 已执行的结果。
     *
     * @param request  请求
     * @param plan     计划
     * @param executed 执行结果
     * @param fromView 来源视图
     * @param toView   目标视图
     * @return 结果
     */
    public static MoveStepResult executed(MoveRequest request, MovePlan plan, MoveResult executed,
        EndpointView fromView, EndpointView toView) {
        return new MoveStepResult(request, plan, executed, fromView, toView, executed.failureCode());
    }

    /**
     * 来源可用量。
     *
     * @return 可用量；没有计划时为 0
     */
    public long available() {
        return plan == null ? 0L : plan.available();
    }

    /**
     * 目标容量。
     *
     * @return 容量；没有计划时为 0
     */
    public long capacity() {
        return plan == null ? 0L : plan.capacity();
    }

    /**
     * 实际搬运量。
     *
     * @return 搬运量；没有执行时为 0
     */
    public long moved() {
        return executed == null ? 0L : executed.moved();
    }

    /**
     * 搬完之后来源剩余量。
     *
     * @return 剩余量；没有执行时为 0
     */
    public long sourceLeft() {
        return executed == null ? 0L : executed.sourceLeft();
    }

    /**
     * 颜色冲突时的可选仓与颜色。
     *
     * @return 候选；不是颜色冲突时为空
     */
    public List<HatchColor> hatchColors() {
        if (executed != null) {
            return executed.hatchColors();
        }
        return plan == null ? List.of() : plan.hatchColors();
    }

    /**
     * 是否成功。
     *
     * @return 成功为 true
     */
    public boolean ok() {
        return failureCode == null;
    }
}

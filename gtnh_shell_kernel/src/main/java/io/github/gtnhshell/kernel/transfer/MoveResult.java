package io.github.gtnhshell.kernel.transfer;

import java.util.List;

/**
 * 一次搬运执行完之后的结果。
 *
 * <p>
 * {@code moved} 是实际写进去的数量，不是计划数量；执行中出意外会退货，退货也失败时
 * {@code failureCode} 为 {@code rollback_failed}，残留量记在 {@code leftover} 里。
 *
 * @param plan        原计划
 * @param moved       实际搬运量
 * @param sourceLeft  搬完之后来源里还剩多少
 * @param failureCode 失败码；成功时为 null
 * @param leftover    退货也失败时卡在手里的数量
 * @param hatchColors 执行前复核发现颜色冲突时的可选仓与颜色；其它情况为空
 */
public record MoveResult(MovePlan plan, long moved, long sourceLeft, String failureCode, long leftover,
    List<HatchColor> hatchColors) {

    /**
     * 旧调用方的构造入口：没有颜色冲突候选。
     *
     * @param plan        原计划
     * @param moved       实际搬运量
     * @param sourceLeft  来源剩余量
     * @param failureCode 失败码
     * @param leftover    退货失败残留量
     */
    public MoveResult(MovePlan plan, long moved, long sourceLeft, String failureCode, long leftover) {
        this(plan, moved, sourceLeft, failureCode, leftover, List.of());
    }

    /**
     * 清单条目数。
     *
     * @return 条目数
     */
    public List<MovePlan.Step> steps() {
        return plan.steps();
    }
}

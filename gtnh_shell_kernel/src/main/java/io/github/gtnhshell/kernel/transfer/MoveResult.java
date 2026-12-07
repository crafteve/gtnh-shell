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
 */
public record MoveResult(MovePlan plan, long moved, long sourceLeft, String failureCode, long leftover) {

    /**
     * 清单条目数。
     *
     * @return 条目数
     */
    public List<MovePlan.Step> steps() {
        return plan.steps();
    }
}

package io.github.gtnhshell.kernel.transfer;

/**
 * 清场的限额参数：种类数、单种物品量、单种流体量、回执清单条数。
 *
 * <p>
 * 默认值只防「不知情误搬」；调用方显式传更大的值时应放行，所以这里只做缺省与下限归一，
 * 不设与物理无关的硬上限。
 *
 * @param kindsLimit 来源内容种类上限
 * @param maxItem    单种物品总量上限
 * @param maxFluid   单种流体总量上限，单位 mB
 * @param stepsLimit 回执清单最多返回几条
 */
public record CleanLimits(int kindsLimit, long maxItem, long maxFluid, int stepsLimit) {

    /** 种类上限缺省值。 */
    public static final int DEFAULT_KINDS_LIMIT = 200;

    /** 单种物品上限缺省值。 */
    public static final long DEFAULT_MAX_ITEM = 10000L;

    /** 单种流体上限缺省值，单位 mB。 */
    public static final long DEFAULT_MAX_FLUID = 10000L;

    /** 回执清单缺省条数。 */
    public static final int DEFAULT_STEPS_LIMIT = 20;

    /** 回执清单条数上限。 */
    public static final int MAX_STEPS_LIMIT = 200;

    /**
     * 按缺省规则归一参数。
     *
     * @param kindsLimit 种类上限，小于等于 0 用缺省
     * @param maxItem    单种物品上限，小于等于 0 用缺省
     * @param maxFluid   单种流体上限，小于等于 0 用缺省
     * @param stepsLimit 清单条数，小于 0 当 0，超过上限截断
     * @return 归一后的限额
     */
    public static CleanLimits of(int kindsLimit, long maxItem, long maxFluid, int stepsLimit) {
        return new CleanLimits(
            kindsLimit <= 0 ? DEFAULT_KINDS_LIMIT : kindsLimit,
            maxItem <= 0L ? DEFAULT_MAX_ITEM : maxItem,
            maxFluid <= 0L ? DEFAULT_MAX_FLUID : maxFluid,
            Math.max(0, Math.min(MAX_STEPS_LIMIT, stepsLimit < 0 ? DEFAULT_STEPS_LIMIT : stepsLimit)));
    }
}

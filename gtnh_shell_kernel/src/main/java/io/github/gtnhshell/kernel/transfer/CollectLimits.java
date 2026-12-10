package io.github.gtnhshell.kernel.transfer;

/**
 * 值守收产物的限额参数：空闲判定与回执条数。
 *
 * <p>
 * 这里刻意没有总时长、总步数或总轮次上限：一个配方跑几分钟是常态，收多收少由料决定，
 * 用数量或时间收手只会让工单在正确工作的时刻错误退出。收场只有两种——机器停住（idleTicks 判定）、
 * 人工 {@code job_cancel}。
 *
 * @param idleTicks  连续多少个 tick 没有动静算机器停住
 * @param stepsLimit 回执清单最多返回几条
 */
public record CollectLimits(int idleTicks, int stepsLimit) {

    /** 空闲判定缺省值，单位 tick；二十 tick 为一秒。 */
    public static final int DEFAULT_IDLE_TICKS = 20;

    /**
     * 按缺省规则归一参数。
     *
     * @param idleTicks  空闲判定，小于等于 0 用缺省
     * @param stepsLimit 清单条数，小于 0 用缺省，超过上限截断
     * @return 归一后的限额
     */
    public static CollectLimits of(int idleTicks, int stepsLimit) {
        return new CollectLimits(
            idleTicks <= 0 ? DEFAULT_IDLE_TICKS : idleTicks,
            Math.max(
                0,
                Math.min(CleanLimits.MAX_STEPS_LIMIT, stepsLimit < 0 ? CleanLimits.DEFAULT_STEPS_LIMIT : stepsLimit)));
    }
}

package io.github.gtnhshell.kernel.transfer;

/**
 * 值守收产物的限额参数：轮次上限、总时长、空闲判定、回执条数。
 *
 * <p>
 * 默认值只防「不知情空转」：不限轮次、三十分钟收手、一秒没动静算停。步数上限直接沿用清场的常量，
 * 不另立一套，免得两份回执的截断规则分叉。
 *
 * @param maxRounds      最多收几轮；0 表示不限
 * @param timeoutSeconds 最长跑多少秒
 * @param idleTicks      连续多少个 tick 没有动静算停
 * @param stepsLimit     回执清单最多返回几条
 */
public record CollectLimits(int maxRounds, int timeoutSeconds, int idleTicks, int stepsLimit) {

    /** 轮次缺省值：不限。 */
    public static final int DEFAULT_MAX_ROUNDS = 0;

    /** 总时长缺省值，单位秒。 */
    public static final int DEFAULT_TIMEOUT_SECONDS = 1800;

    /** 空闲判定缺省值，单位 tick；二十 tick 为一秒。 */
    public static final int DEFAULT_IDLE_TICKS = 20;

    /**
     * 按缺省规则归一参数。
     *
     * @param maxRounds      轮次上限，小于 0 当 0（不限）
     * @param timeoutSeconds 总时长，小于等于 0 用缺省
     * @param idleTicks      空闲判定，小于等于 0 用缺省
     * @param stepsLimit     清单条数，小于 0 用缺省，超过上限截断
     * @return 归一后的限额
     */
    public static CollectLimits of(int maxRounds, int timeoutSeconds, int idleTicks, int stepsLimit) {
        return new CollectLimits(
            Math.max(DEFAULT_MAX_ROUNDS, maxRounds),
            timeoutSeconds <= 0 ? DEFAULT_TIMEOUT_SECONDS : timeoutSeconds,
            idleTicks <= 0 ? DEFAULT_IDLE_TICKS : idleTicks,
            Math.max(
                0,
                Math.min(CleanLimits.MAX_STEPS_LIMIT, stepsLimit < 0 ? CleanLimits.DEFAULT_STEPS_LIMIT : stepsLimit)));
    }

    /**
     * 总时长的毫秒形式。
     *
     * @return 毫秒数
     */
    public long timeoutMillis() {
        return timeoutSeconds * 1000L;
    }
}

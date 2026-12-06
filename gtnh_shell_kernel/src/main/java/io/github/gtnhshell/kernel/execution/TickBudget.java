package io.github.gtnhshell.kernel.execution;

/**
 * 每 tick 的时间预算：单控制台八毫秒，全服二十毫秒。
 *
 * <p>
 * 二十毫秒是兜底的保险：一个 tick 只有五十毫秒，世界、怪物、红石都要用。
 * 真出现几十个控制台同时有活干的极端情况，也保证游戏不会被我们卡成幻灯片。
 */
public final class TickBudget {

    /** 单个控制台每个 tick 的预算。 */
    public static final long PER_CONSOLE_NANOS = 8_000_000L;

    /** 全服每个 tick 的总预算。 */
    public static final long TOTAL_NANOS = 20_000_000L;

    /** 本 tick 开始时刻。 */
    private static long tickStart;

    private TickBudget() {}

    /** 标记一个新 tick 的开始。 */
    public static void begin() {
        tickStart = System.nanoTime();
    }

    /**
     * 本 tick 的总预算是否已用完。
     *
     * @return 用完为 true
     */
    public static boolean exhausted() {
        return System.nanoTime() - tickStart >= TOTAL_NANOS;
    }
}

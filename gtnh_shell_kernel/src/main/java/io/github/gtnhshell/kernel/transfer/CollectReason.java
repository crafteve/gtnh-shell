package io.github.gtnhshell.kernel.transfer;

/**
 * 值守收产物的结束原因词表，以及「机器为什么停」到原因的唯一映射。
 *
 * <p>
 * 原因只看机器的配方检查结果：没料了归 {@link #NO_INPUT}，其余非空值一律归 {@link #STALLED}，
 * 读不到归 {@link #ENDED}。映射只在这里写一份，操作器与回执都不许各判一遍。
 */
public final class CollectReason {

    /** 没料了：检查结果说缺输入或没有可用配方。 */
    public static final String NO_INPUT = "no_input";

    /** 卡住了：缺电、输出满等机器自己说不清的停法。 */
    public static final String STALLED = "stalled";

    /** 停了但读不到原因。 */
    public static final String ENDED = "ended";

    /** 跑满了总时长。 */
    public static final String TIMEOUT = "timeout";

    /** 收满约定的轮次。 */
    public static final String MAX_ROUNDS = "max_rounds";

    /** 被取消。 */
    public static final String CANCELLED = "cancelled";

    /** 产物完全不符合 expect 名单。 */
    public static final String UNEXPECTED_OUTPUT = "unexpected_output";

    /** 机器不在了：被拆、区块卸载、未成形或维度不符。 */
    public static final String MACHINE_MISSING = "machine_missing";

    /** 目标装不下。 */
    public static final String DEST_FULL = "dest_full";

    private CollectReason() {}

    /**
     * 由配方检查结果判结束原因。
     *
     * <p>
     * 用包含而不是相等：检查结果的序列化形态在不同 GT 版本里会带后缀，相等匹配一改版就失效。
     *
     * @param check 检查结果 id，可为 null
     * @return no_input、stalled 或 ended
     */
    public static String ofCheck(String check) {
        if (check == null || check.isEmpty()) {
            return ENDED;
        }
        if (check.contains("insufficient_input") || check.contains("no_recipe")) {
            return NO_INPUT;
        }
        return STALLED;
    }
}

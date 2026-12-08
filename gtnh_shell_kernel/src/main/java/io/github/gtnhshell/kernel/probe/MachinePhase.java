package io.github.gtnhshell.kernel.probe;

/**
 * 机器运行状态的三态判定：在跑、卡住、闲着。
 *
 * <p>
 * 单方块与多方的状态字段不同，但判定口径必须一致；这里集中一份，探针与清场工具共用，
 * 避免出现「探针说在跑、清场说没跑」的分裂。
 */
public final class MachinePhase {

    /** 正在加工。 */
    public static final String RUNNING = "running";

    /** 缺电、输出满等原因卡住，没有在跑。 */
    public static final String BLOCKED = "blocked";

    /** 闲着。 */
    public static final String IDLE = "idle";

    private MachinePhase() {}

    /**
     * 由配方检查结果与进度判定状态。
     *
     * <p>
     * 有进度就是跑；缺电或输出满算卡住；其余算闲着。
     *
     * @param check         配方检查结果 id，可为 null
     * @param progressNow   当前进度
     * @param progressTotal 总进度
     * @return running、blocked 或 idle
     */
    public static String of(String check, int progressNow, int progressTotal) {
        if ("success".equals(check)) {
            return RUNNING;
        }
        if (progressNow > 0 && progressTotal > 0) {
            return RUNNING;
        }
        if (check != null) {
            if (check.endsWith("_output_full") || check.startsWith("insufficient_")) {
                return BLOCKED;
            }
        }
        return IDLE;
    }
}

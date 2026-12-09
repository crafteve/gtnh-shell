package io.github.gtnhshell.kernel.probe;

/**
 * 单方块机器的罐区间划分：哪几个罐是进料、哪几个是产物。
 *
 * <p>
 * GT 的单方块机器用 {@code hasInputFluidSlot} / {@code hasOutputFluidSlot} 两个布尔决定它有几个罐、
 * 每个罐是干嘛的。不能按「罐的数量」猜：流体提取机只有一个罐，但那是产物罐，猜成进料罐会误导调用方。
 * 两个开关都读不到时才退回按数量猜。
 *
 * <p>
 * 这里只做一次纯计算，探针的分组与搬运的输出侧读取共用同一份划分，避免两处各猜一遍。
 */
public final class TankLayout {

    private TankLayout() {}

    /**
     * 一段连续的罐下标。
     *
     * @param start 起始下标（含）
     * @param count 数量
     */
    public record Range(int start, int count) {

        /**
         * 是否为空区间。
         *
         * @return 没有罐时为 true
         */
        public boolean isEmpty() {
            return count <= 0;
        }

        /**
         * 结束下标（不含）。
         *
         * @return 结束下标
         */
        public int end() {
            return start + count;
        }
    }

    /**
     * 进料罐区间。
     *
     * @param hasInput  机器是否声明了进料罐；null 表示读不到
     * @param hasOutput 机器是否声明了产物罐；null 表示读不到
     * @param tankCount 罐总数
     * @return 区间；没有进料罐时为空区间
     */
    public static Range input(Boolean hasInput, Boolean hasOutput, int tankCount) {
        boolean input = Boolean.TRUE.equals(hasInput);
        boolean output = Boolean.TRUE.equals(hasOutput);
        if (tankCount <= 0) {
            return new Range(0, 0);
        }
        if (input && output) {
            return new Range(0, 1);
        }
        if (input) {
            return new Range(0, tankCount);
        }
        if (output) {
            return new Range(0, 0);
        }
        return tankCount >= 2 ? new Range(0, 1) : new Range(0, tankCount);
    }

    /**
     * 产物罐区间。
     *
     * @param hasInput  机器是否声明了进料罐；null 表示读不到
     * @param hasOutput 机器是否声明了产物罐；null 表示读不到
     * @param tankCount 罐总数
     * @return 区间；没有产物罐时为空区间
     */
    public static Range output(Boolean hasInput, Boolean hasOutput, int tankCount) {
        boolean input = Boolean.TRUE.equals(hasInput);
        boolean output = Boolean.TRUE.equals(hasOutput);
        if (tankCount <= 0) {
            return new Range(0, 0);
        }
        if (input && output) {
            return new Range(1, tankCount - 1);
        }
        if (output) {
            return new Range(0, tankCount);
        }
        if (input) {
            return new Range(0, 0);
        }
        return tankCount >= 2 ? new Range(1, tankCount - 1) : new Range(0, 0);
    }
}

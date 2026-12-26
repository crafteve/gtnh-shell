package io.github.gtnhshell.kernel.identity;

/**
 * 从配方侧可用功率换算有效配方档位。
 *
 * <p>
 * 算法照 GT5U 5.09.54.265 的字节码来：{@code ProcessingLogic} 把
 * {@code availableVoltage * availableAmperage} 交给 {@code ParallelHelper} 当可用总功率；
 * {@code OverclockCalculator} 另外用 {@code maxTierSkips} 限制单配方原始 EU/t 最高到
 * {@code availableVoltage * 4^maxTierSkips}。两条同时满足的功率上限才是真正能吃下的配方档位，
 * 再按 {@code GTUtility.getTier} 的阈值换档名。
 *
 * <p>
 * 纯算术，不碰游戏类，可以脱离游戏直接测。
 */
public final class RecipeVoltage {

    /** GT 电压档位表里 ULV 的上限。 */
    private static final long ULV_MAX = 8L;

    /** GT 电压表的最大可表示电压。 */
    private static final long MAX_TABLE_VOLTAGE = 2147483648L;

    /** 超过电压表上限时 GT 给的档位序号。 */
    private static final long OVERFLOW_TIER = 15L;

    private RecipeVoltage() {}

    /**
     * 按 GT 的阈值把电压换算成档位序号。
     *
     * @param voltage 电压或可用总功率
     * @return 档位序号，0 是 ULV
     */
    public static long tierIndex(long voltage) {
        if (voltage <= ULV_MAX) {
            return 0L;
        }
        if (voltage > MAX_TABLE_VOLTAGE) {
            return OVERFLOW_TIER;
        }
        return (64L - Long.numberOfLeadingZeros(voltage - 1L) - 2L) / 2L;
    }

    /**
     * 单配方原始 EU/t 的上限。
     *
     * @param machineVoltage 配方侧可用电压
     * @param maxTierSkips   允许跨过的档位数
     * @return 上限；不限档时返回长整最大值
     */
    public static long maxAllowedRecipeEUt(long machineVoltage, int maxTierSkips) {
        if (maxTierSkips == Integer.MAX_VALUE) {
            return Long.MAX_VALUE;
        }
        double allowed = Math.floor(machineVoltage * Math.pow(4.0d, maxTierSkips));
        if (allowed >= Long.MAX_VALUE) {
            return Long.MAX_VALUE;
        }
        return (long) allowed;
    }

    /**
     * 电压乘电流，溢出时取长整最大值。
     *
     * @param averageVoltage 配方侧可用电压
     * @param amperage       配方侧可用电流
     * @return 可用总功率；任一输入不为正时为 0
     */
    public static long availableEUt(long averageVoltage, long amperage) {
        if (averageVoltage <= 0 || amperage <= 0) {
            return 0L;
        }
        if (averageVoltage > Long.MAX_VALUE / amperage) {
            return Long.MAX_VALUE;
        }
        return averageVoltage * amperage;
    }

    /**
     * 有效配方档位名。
     *
     * @param averageVoltage 配方侧可用电压
     * @param amperage       配方侧可用电流
     * @param maxTierSkips   允许跨过的档位数
     * @return 档位名；无法供电时为 unknown
     */
    public static String effectiveTier(long averageVoltage, long amperage, int maxTierSkips) {
        long available = availableEUt(averageVoltage, amperage);
        if (available <= 0) {
            return "unknown";
        }
        long allowed = maxAllowedRecipeEUt(averageVoltage, maxTierSkips);
        long effective = Math.min(available, allowed);
        if (effective <= 0) {
            return "unknown";
        }
        return Tiers.of(tierIndex(effective));
    }
}

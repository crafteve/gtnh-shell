package io.github.gtnhshell.kernel.identity;

/**
 * 电压等级序号到名字的映射。
 *
 * <p>
 * 只做序号到可读名字的转换，越界时给 T序号 而不是抛异常，避免一个奇怪的等级让整个探针失败。
 */
public final class Tiers {

    /** 等级名表，下标就是等级序号。 */
    private static final String[] NAMES = { "ULV", "LV", "MV", "HV", "EV", "IV", "LuV", "ZPM", "UV", "UHV", "UEV",
        "UIV", "UMV", "UXV", "MAX" };

    private Tiers() {}

    /**
     * 取等级名。
     *
     * @param tier 等级序号，0 表示 ULV
     * @return 名字；超出已知范围时给 T加序号
     */
    public static String of(long tier) {
        if (tier < 0 || tier >= NAMES.length) {
            return "T" + tier;
        }
        return NAMES[(int) tier];
    }
}

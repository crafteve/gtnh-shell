package io.github.gtnhshell.kernel.probe;

/**
 * 槽位角色：决定这个槽能不能作为搬运的源或目标。
 *
 * <p>
 * 角色来自机器自身的布局（输入起点、输出起点、电路槽、特殊槽），不从内容物反推——空槽也必须能回答
 * 自己是哪一类。
 */
public enum SlotRole {

    /** 输入槽。 */
    INPUT("input"),

    /** 输出槽，只出不进。 */
    OUTPUT("output"),

    /** 电路槽，配置用，不参与物料搬运。 */
    CIRCUIT("circuit"),

    /** 特殊槽，不参与配方。 */
    SPECIAL("special"),

    /** 布局里没有明确语义的槽位。 */
    UNKNOWN("unknown");

    private final String wire;

    SlotRole(String wire) {
        this.wire = wire;
    }

    /**
     * 线上写法。
     *
     * @return 小写角色名
     */
    public String wire() {
        return wire;
    }
}

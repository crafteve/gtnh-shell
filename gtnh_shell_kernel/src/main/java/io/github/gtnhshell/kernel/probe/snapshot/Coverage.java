package io.github.gtnhshell.kernel.probe.snapshot;

/**
 * 这份探测数据有多可信。
 *
 * <p>
 * 它唯一的作用是区分「我知道这里没有输入槽」和「我不知道这里有没有输入槽」。把后者说成前者，
 * 会让读报告的一方做出错误决定。
 */
public enum Coverage {

    /** GT 多方块控制器：成型、维修、每个仓都读得到。 */
    GT_MULTIBLOCK("gt_multiblock"),

    /** GT 单方块机器：槽位角色、配方、进度读得到。 */
    GT_SINGLE("gt_single"),

    /** 只识别为普通容器：知道有几格和里面有什么，不知道角色。 */
    INVENTORY("inventory"),

    /** 连格子都读不出。 */
    UNKNOWN("unknown");

    /** JSON 里用的名字。 */
    private final String jsonName;

    Coverage(String jsonName) {
        this.jsonName = jsonName;
    }

    /**
     * JSON 里用的名字。
     *
     * @return 小写下划线形式
     */
    public String jsonName() {
        return jsonName;
    }
}

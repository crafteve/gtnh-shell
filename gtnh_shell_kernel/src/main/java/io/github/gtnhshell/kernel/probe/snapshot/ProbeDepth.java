package io.github.gtnhshell.kernel.probe.snapshot;

/**
 * 输出详细程度。
 *
 * <p>
 * 采集永远读同一份数据，深度只影响投影时放多少字段出来。先只实现 standard。
 */
public enum ProbeDepth {

    /** 只给统计数字：够不够、满没满。 */
    SUMMARY("summary"),

    /** 槽位分组加内容：往哪塞、塞了多少。 */
    STANDARD("standard"),

    /** 再加上排错用的字段。 */
    FULL("full");

    /** 请求里用的名字。 */
    private final String jsonName;

    ProbeDepth(String jsonName) {
        this.jsonName = jsonName;
    }

    /**
     * 请求里用的名字。
     *
     * @return 小写形式
     */
    public String jsonName() {
        return jsonName;
    }

    /**
     * 按名字取深度，认不出时给 standard。
     *
     * @param name 请求里的名字
     * @return 深度
     */
    public static ProbeDepth of(String name) {
        if (name != null) {
            for (ProbeDepth depth : values()) {
                if (depth.jsonName.equals(name)) {
                    return depth;
                }
            }
        }
        return STANDARD;
    }
}

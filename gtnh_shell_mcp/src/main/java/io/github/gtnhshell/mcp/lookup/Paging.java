package io.github.gtnhshell.mcp.lookup;

/**
 * 分页窗口：把总数、起始下标与条数换算成取数区间。
 *
 * <p>
 * 纯逻辑，不引用游戏类，可在 JUnit 里直接测。
 * </p>
 */
public final class Paging {

    /** 起始下标（含）。 */
    public final int from;

    /** 结束下标（不含）。 */
    public final int to;

    /** 下一页的起点；没有下一页时为 null。 */
    public final Integer nextOffset;

    /**
     * 构造分页窗口。
     *
     * @param from       起始下标。
     * @param to         结束下标。
     * @param nextOffset 下一页起点。
     */
    private Paging(int from, int to, Integer nextOffset) {
        this.from = from;
        this.to = to;
        this.nextOffset = nextOffset;
    }

    /**
     * 计算分页窗口。
     *
     * @param total  命中总数。
     * @param offset 起始下标。
     * @param limit  返回条数。
     * @return 分页窗口。
     */
    public static Paging of(int total, int offset, int limit) {
        int safeTotal = Math.max(0, total);
        int from = Math.min(Math.max(0, offset), safeTotal);
        int to = Math.min(from + Math.max(1, limit), safeTotal);
        return new Paging(from, to, to < safeTotal ? Integer.valueOf(to) : null);
    }

    /**
     * 本页条数。
     *
     * @return 条数。
     */
    public int size() {
        return to - from;
    }
}

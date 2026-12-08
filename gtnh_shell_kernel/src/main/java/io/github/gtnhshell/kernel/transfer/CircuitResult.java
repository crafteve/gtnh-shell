package io.github.gtnhshell.kernel.transfer;

import java.util.List;
import java.util.Objects;

/**
 * 一次配电路的结果：每个虚拟电路板槽改前改后是什么，以及哪些仓没有电路槽。
 *
 * @param target      绑定 id
 * @param circuit     目标电路号；0 表示清空
 * @param kind        single / multiblock；解析失败时为 null
 * @param rows        每个电路槽的结果
 * @param skipped     被跳过的仓
 * @param failureCode 失败码；成功时为 null
 */
public record CircuitResult(String target, int circuit, String kind, List<Row> rows, List<SkipRow> skipped,
    String failureCode) {

    /**
     * 一个电路槽的改前改后。
     *
     * @param hatchId  仓 id；单方块用绑定 id
     * @param previous 改前电路号；空槽为 null
     * @param current  改后电路号；清空后为 null
     * @param changed  是否真的改了
     */
    public record Row(String hatchId, Integer previous, Integer current, boolean changed) {}

    /**
     * 被跳过的仓。
     *
     * @param hatchId 仓 id
     * @param reason  跳过原因
     */
    public record SkipRow(String hatchId, String reason) {}

    /**
     * 造一行结果，是否变化由改前改后算出来，调用方不用手写。
     *
     * @param hatchId  仓 id
     * @param previous 改前
     * @param current  改后
     * @return 一行结果
     */
    public static Row row(String hatchId, Integer previous, Integer current) {
        return new Row(hatchId, previous, current, !Objects.equals(previous, current));
    }

    /**
     * 造一个尚未开始写的失败结果。
     *
     * @param target  绑定 id
     * @param circuit 目标电路号
     * @param code    失败码
     * @return 失败结果
     */
    public static CircuitResult failed(String target, int circuit, String code) {
        return new CircuitResult(target, circuit, null, List.of(), List.of(), code);
    }

    /**
     * 是否成功。
     *
     * @return 成功为 true
     */
    public boolean ok() {
        return failureCode == null;
    }

    /**
     * 真正改动过的槽数。
     *
     * @return 改动条数
     */
    public int changedCount() {
        int count = 0;
        for (Row row : rows) {
            if (row.changed()) {
                count++;
            }
        }
        return count;
    }
}

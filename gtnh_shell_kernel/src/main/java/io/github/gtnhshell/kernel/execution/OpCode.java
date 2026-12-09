package io.github.gtnhshell.kernel.execution;

/**
 * 操作码：网络上只传数字，由服务端映射到具体操作器。
 *
 * <p>
 * 加新工具时必须来这里加一行，并同步 {@code OperatorFactory}；漏了会在收包时回 {@code bad_op}。
 */
public final class OpCode {

    /** 列出某个控制台的全部绑定。 */
    public static final int LIST_BINDINGS = 1;

    /** 查询一张工单的结果或进度。 */
    public static final int JOB_STATUS = 2;

    /** 取消一张工单。 */
    public static final int JOB_CANCEL = 3;

    /** 列出某个控制台下活着的与已完成的工单。 */
    public static final int JOB_LIST = 4;

    /** 探一个方块：读结构、内容与运行状态。 */
    public static final int PROBE = 5;

    /** 列库存：目录视图或某个来源的明细。 */
    public static final int LIST_ITEMS = 6;

    /** 在库存里找东西：按 id 清单统计。 */
    public static final int FIND_ITEMS = 7;

    /** 搬东西：把一种物品或流体从来源搬到目标。 */
    public static final int MOVE = 8;

    /** 清场：把一台机器的输入输出槽与罐搬到网络或仓库。 */
    public static final int CLEAN = 9;

    /** 配电路：把一台机器的虚拟电路板槽统一设成同一号或清空。 */
    public static final int SET_CIRCUIT = 10;

    /** 值守收产物：机器运行中不停把产物搬走，直到机器停住。 */
    public static final int COLLECT = 11;

    private OpCode() {}
}

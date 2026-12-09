package io.github.gtnhshell.kernel.execution;

/**
 * 操作器：一件能分很多次做完的工作。
 *
 * <p>
 * 主线程每 tick 给它一次机会，它只做一小段就返回。这样「等机器加工完再搬产物」这类活
 * 不需要阻塞主线程，只要在等的时候回 {@link Outcome#WAITING}。
 *
 * <p>
 * 实现必须只碰主线程能碰的东西，不许持有玩家或世界对象，需要时按名字与坐标现查。
 */
public interface Operator {

    /**
     * 推进一小段。
     *
     * @return 推进结果
     */
    Outcome step();

    /**
     * 终态的结果 JSON；{@link Outcome#DONE} 时有效。
     *
     * @return 结果文本；非终态时为 null
     */
    String payloadJson();

    /**
     * 失败时的错误码；{@link Outcome#FAILED} 时有效。
     *
     * @return 错误码；非失败时为 null
     */
    String failureCode();

    /**
     * 运行中的进度明细，供查询工单时带回。
     *
     * <p>
     * 明细是不带 {@code state} 与 {@code job} 的 JSON 对象文本，信封由结果层统一补；
     * 返回 null 表示没有额外明细，查询回执保持 {@code {state, job}} 的原形状。
     *
     * <p>
     * 实现不得抛异常：本方法在收包路径上直接调用，没有兜底，抛出去会让这次查询收不到回执。
     *
     * @return 明细 JSON；没有时为 null
     */
    default String progressJson() {
        return null;
    }

    /**
     * 取消时的现场明细。
     *
     * <p>
     * 明细是不带 {@code state} 与 {@code job} 的 JSON 对象文本，信封由结果层统一补；
     * 返回 null 表示没有额外明细，取消回执保持 {@code {state, job}} 的原形状。
     *
     * <p>
     * 实现不得抛异常：本方法在收包路径上直接调用，没有兜底，抛出去会让这次取消收不到回执。
     *
     * @return 明细 JSON；没有时为 null
     */
    default String cancelPayloadJson() {
        return null;
    }

    /** 一步的结果。 */
    enum Outcome {

        /** 做完了。 */
        DONE,

        /** 还没完，下 tick 接着来。 */
        CONTINUE,

        /** 在等外部条件，这 tick 不占预算。 */
        WAITING,

        /** 无法完成。 */
        FAILED
    }
}

package io.github.gtnhshell.kernel.execution.operator;

import io.github.gtnhshell.kernel.execution.Operator;

/**
 * 操作器的共用底：结果文本与失败码只写一遍。
 *
 * <p>
 * 子类只管推进与拼装，收尾都调这里：做完调 {@code done}，做不成调 {@code failed}。
 */
public abstract class BaseOperator implements Operator {

    /** 结果文本。 */
    protected String payload;

    /** 失败码。 */
    protected String failureCode;

    @Override
    public String payloadJson() {
        return payload;
    }

    @Override
    public String failureCode() {
        return failureCode;
    }

    /**
     * 记成功。
     *
     * @param result 结果文本
     * @return 完成
     */
    protected Outcome done(String result) {
        payload = result;
        return Outcome.DONE;
    }

    /**
     * 记失败。
     *
     * @param code 失败码
     * @return 失败
     */
    protected Outcome failed(String code) {
        failureCode = code;
        return Outcome.FAILED;
    }

    /**
     * 记失败并带结果。
     *
     * @param code   失败码
     * @param result 结果文本
     * @return 失败
     */
    protected Outcome failed(String code, String result) {
        failureCode = code;
        payload = result;
        return Outcome.FAILED;
    }
}

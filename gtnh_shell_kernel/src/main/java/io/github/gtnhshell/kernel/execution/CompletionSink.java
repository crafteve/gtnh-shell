package io.github.gtnhshell.kernel.execution;

/**
 * 操作器收尾时的去向：队列只管干完，存结果与发回包交给执行层外的调用方。
 */
public interface CompletionSink {

    /**
     * 一项工作结束。
     *
     * @param entry   结束的那一项
     * @param payload 终态结果 JSON
     */
    void completed(QueueEntry entry, String payload);
}

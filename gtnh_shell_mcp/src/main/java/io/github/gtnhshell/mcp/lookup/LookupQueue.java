package io.github.gtnhshell.mcp.lookup;

import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * 单线程查询队列：物品检索与配方查询都在这里跑，不占用游戏主线程、也不占用 MCP 工具线程。
 *
 * <p>
 * 依据 docs/草稿纸/01-NEI查询独立队列实验.md：单线程队列跑 NEI 查询零异常、结果与主线程一致、约快 1.8 倍。
 * 队列长度无限制，但每次提交都带超时，超时后丢弃结果继续下一个任务。
 * </p>
 */
public final class LookupQueue {

    /** 队列线程名。 */
    private static final String THREAD_NAME = "gtnh-shell-lookup";

    /** 唯一的查询线程。 */
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, THREAD_NAME);
        thread.setDaemon(true);
        return thread;
    });

    /** 工具类不实例化。 */
    private LookupQueue() {}

    /**
     * 提交一个查询任务并等待结果。
     *
     * @param task          查询任务。
     * @param timeoutMillis 等待毫秒数。
     * @param <T>           结果类型。
     * @return 任务结果。
     * @throws Exception 任务失败或超时。
     */
    public static <T> T submit(Callable<T> task, long timeoutMillis) throws Exception {
        Future<T> future = WORKER.submit(task);
        try {
            return future.get(timeoutMillis, TimeUnit.MILLISECONDS);
        } catch (TimeoutException timeout) {
            future.cancel(true);
            throw timeout;
        } catch (ExecutionException failure) {
            Throwable cause = failure.getCause();
            if (cause instanceof Exception) throw (Exception) cause;
            throw failure;
        }
    }
}

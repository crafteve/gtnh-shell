package io.github.gtnhshell.mcp.game;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.Callable;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import io.github.gtnhshell.mcp.protocol.RequestDeadline;

/**
 * 网络线程在这里等，游戏线程只取活不等待。
 */
public final class GameTaskQueue {

    /** 待办纸条箱。 */
    private final ArrayBlockingQueue<FutureTask<?>> pending;

    /**
     * 构造队列。
     *
     * @param capacity 容量。
     */
    public GameTaskQueue(int capacity) {
        pending = new ArrayBlockingQueue<>(capacity);
    }

    /**
     * 提交并等结果。
     *
     * @param action        业务。
     * @param timeoutMillis 超时毫秒。
     * @param <T>           返回类型。
     * @return 业务返回值。
     * @throws Exception 业务异常或超时。
     */
    public <T> T submitAndWait(Callable<T> action, long timeoutMillis) throws Exception {
        final long deadline = RequestDeadline
            .constrain(System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMillis));
        if (System.nanoTime() >= deadline) {
            throw new TimeoutException("Request expired before game queue submission");
        }
        FutureTask<T> task = new FutureTask<>(() -> {
            if (System.nanoTime() >= deadline) {
                throw new TimeoutException("Request expired before game tick");
            }
            return action.call();
        });
        if (!pending.offer(task)) {
            throw new IllegalStateException("busy: game request queue is full");
        }
        try {
            return task.get(Math.max(1L, deadline - System.nanoTime()), TimeUnit.NANOSECONDS);
        } catch (ExecutionException e) {
            Throwable cause = e.getCause();
            if (cause instanceof Exception) {
                throw (Exception) cause;
            }
            throw new IllegalStateException("Game task failed", cause);
        } catch (CancellationException e) {
            throw new IllegalStateException("world_changed: game context changed before request completed", e);
        } finally {
            task.cancel(false);
            pending.remove(task);
        }
    }

    /**
     * 游戏线程取活，最多取指定个数与时间预算。
     *
     * @param maxTasks    最多个数。
     * @param budgetNanos 时间预算纳秒。
     */
    public void drain(int maxTasks, long budgetNanos) {
        long start = System.nanoTime();
        for (int i = 0; i < maxTasks; i++) {
            FutureTask<?> task = pending.poll();
            if (task == null) {
                return;
            }
            task.run();
            if (System.nanoTime() - start >= budgetNanos) {
                return;
            }
        }
    }

    /**
     * 作废全部待办。
     */
    public void invalidate() {
        FutureTask<?> task;
        while ((task = pending.poll()) != null) {
            task.cancel(false);
        }
    }

    /**
     * 取待办数。
     *
     * @return 待办数。
     */
    public int size() {
        return pending.size();
    }
}

package io.github.gtnhshell.mcp.protocol;

import java.util.concurrent.Callable;
import java.util.concurrent.TimeoutException;

/**
 * 把 HTTP 与工具的绝对截止时间透传进游戏队列的同步提交，MCP 工作线程专用。
 */
public final class RequestDeadline {

    /** 当前线程的截止时间。 */
    private static final ThreadLocal<Long> CURRENT = new ThreadLocal<>();

    /** 工具类不实例化。 */
    private RequestDeadline() {}

    /**
     * 游戏队列取更早的截止时间，即使超时取消还没排期也一样。
     *
     * @param requestedDeadlineNanos 请求的截止时间。
     * @return 生效的截止时间。
     */
    public static long constrain(long requestedDeadlineNanos) {
        Long inherited = CURRENT.get();
        return inherited == null ? requestedDeadlineNanos : Math.min(inherited, requestedDeadlineNanos);
    }

    /**
     * 在截止时间内执行业务。
     *
     * @param deadlineNanos 截止时间。
     * @param action        业务。
     * @param <T>           返回类型。
     * @return 业务返回值。
     * @throws Exception 业务异常或超时。
     */
    static <T> T call(long deadlineNanos, Callable<T> action) throws Exception {
        if (System.nanoTime() >= deadlineNanos) {
            throw new TimeoutException("Request deadline elapsed before tool execution");
        }
        Long previous = CURRENT.get();
        CURRENT.set(previous == null ? deadlineNanos : Math.min(previous, deadlineNanos));
        try {
            return action.call();
        } finally {
            if (previous == null) {
                CURRENT.remove();
            } else {
                CURRENT.set(previous);
            }
        }
    }
}

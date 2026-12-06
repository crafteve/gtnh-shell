package io.github.gtnhshell.kernel.bridge;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * 待回包表：按请求号记住「我还在等哪一次调用」。
 *
 * <p>
 * 生产者是任意调用线程（工具的 HTTP 线程），消费者是客户端主线程上的收包处理，
 * 所以用并发容器。表项在拿到结果或放弃等待时立即删除，不留残余。
 */
final class PendingRequests {

    /** 请求号到等待者的映射。 */
    private static final Map<String, Wait> WAITS = new ConcurrentHashMap<>();

    private PendingRequests() {}

    /**
     * 生成一个请求号。
     *
     * @return 形如 r-3f9a1c7b 的号
     */
    static String nextId() {
        return "r-" + UUID.randomUUID()
            .toString()
            .substring(0, 8);
    }

    /**
     * 登记一次等待。
     *
     * @param requestId 请求号
     * @return 等待者
     */
    static Wait begin(String requestId) {
        Wait wait = new Wait();
        WAITS.put(requestId, wait);
        return wait;
    }

    /**
     * 收到受理回执。
     *
     * @param requestId 请求号
     */
    static void accepted(String requestId) {
        Wait wait = WAITS.get(requestId);
        if (wait != null) {
            wait.accepted = true;
        }
    }

    /**
     * 收到最终结果。
     *
     * @param requestId 请求号
     * @param payload   结果 JSON
     */
    static void completed(String requestId, String payload) {
        Wait wait = WAITS.get(requestId);
        if (wait != null) {
            wait.future.complete(payload);
        }
    }

    /**
     * 等待结果。
     *
     * @param wait          等待者
     * @param timeoutMillis 等待毫秒数
     * @return 结果文本；超时或中断时为 null
     */
    static String await(Wait wait, long timeoutMillis) {
        try {
            return wait.future.get(timeoutMillis, TimeUnit.MILLISECONDS);
        } catch (TimeoutException timeout) {
            return null;
        } catch (InterruptedException interrupted) {
            Thread.currentThread()
                .interrupt();
            return null;
        } catch (ExecutionException failed) {
            return null;
        }
    }

    /**
     * 忘掉一次等待。
     *
     * @param requestId 请求号
     */
    static void forget(String requestId) {
        WAITS.remove(requestId);
    }

    /** 一次等待的状态。 */
    static final class Wait {

        /** 结果。 */
        final CompletableFuture<String> future = new CompletableFuture<>();

        /** 是否已收到受理回执。 */
        volatile boolean accepted;
    }
}

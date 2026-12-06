package io.github.gtnhshell.kernel.bridge;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import net.minecraft.server.MinecraftServer;

/**
 * 对外门面：mcp 通过反射调这里的方法，参数与返回都是原生类型。
 *
 * <p>
 * 静态初始化不许碰任何游戏类——mcp 只装客户端时也会反射到这个类，一碰游戏类就炸。游戏类只在方法体内出现。
 */
public final class KernelBridge {

    /** 契约版本；返回 JSON 顶层必带。 */
    public static final int BRIDGE_VERSION = 1;

    /** 等待上限。 */
    private static final long TIMEOUT_MILLIS = 2000L;

    private KernelBridge() {}

    /**
     * 探读一个方块。
     *
     * @param dim 维度 id
     * @param x   方块坐标
     * @param y   方块坐标
     * @param z   方块坐标
     * @return JSON 文本
     */
    public static String probeBlock(int dim, int x, int y, int z) {
        return submit("probe", "", dim, x, y, z);
    }

    /**
     * 读指定控制台的绑定表。
     *
     * @param consoleId 控制台身份令牌
     * @return JSON 文本
     */
    public static String listBindings(String consoleId) {
        return submit("bindings", consoleId, 0, 0, 0, 0);
    }

    /** 投递并等待。 */
    private static String submit(String op, String consoleId, int dim, int x, int y, int z) {
        if (MinecraftServer.getServer() == null) {
            return BridgeCodec.error("no_server");
        }
        if (ServerExecutor.QUEUE.size() >= ServerExecutor.MAX_PENDING) {
            return BridgeCodec.error("busy");
        }
        CompletableFuture<String> future = new CompletableFuture<>();
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(TIMEOUT_MILLIS);
        ServerExecutor.QUEUE.add(new BridgeRequest(op, consoleId, dim, x, y, z, deadline, future));
        try {
            return future.get(TIMEOUT_MILLIS + 500L, TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            return BridgeCodec.error("timeout");
        } catch (InterruptedException e) {
            Thread.currentThread()
                .interrupt();
            return BridgeCodec.error("timeout");
        } catch (Exception e) {
            return BridgeCodec.error("internal_error");
        }
    }
}

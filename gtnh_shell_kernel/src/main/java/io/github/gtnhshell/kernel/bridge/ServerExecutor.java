package io.github.gtnhshell.kernel.bridge;

import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import io.github.gtnhshell.kernel.probe.BlockProber;
import io.github.gtnhshell.kernel.probe.ConsoleProbe;

/**
 * 服务端执行器：把队列里的请求放到服务端 tick 里执行。
 *
 * <p>
 * tick 事件只认 {@code FMLCommonHandler.instance().bus()}，注册到 Forge 总线不会报错、只是永远不触发。
 * 注册与反注册必须成对：服务端停止时把所有挂起请求以 {@code server_stopped} 唤醒。
 */
public final class ServerExecutor {

    /** 待执行队列；生产者是任意线程，消费者只有服务端主线程。 */
    static final Queue<BridgeRequest> QUEUE = new ConcurrentLinkedQueue<>();

    /** 队列上限。 */
    static final int MAX_PENDING = 32;

    private static final ServerExecutor INSTANCE = new ServerExecutor();

    private ServerExecutor() {}

    /**
     * 随服务端启动注册 tick 监听。
     */
    public static void start() {
        FMLCommonHandler.instance()
            .bus()
            .register(INSTANCE);
    }

    /**
     * 随服务端停止反注册，并唤醒所有挂起请求。
     */
    public static void stop() {
        FMLCommonHandler.instance()
            .bus()
            .unregister(INSTANCE);
        drainWithError("server_stopped");
    }

    /**
     * 服务端 tick：取出请求、丢弃过期项、执行其余。
     *
     * @param event tick 事件
     */
    @SubscribeEvent
    public void onTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        BridgeRequest request;
        while ((request = QUEUE.poll()) != null) {
            if (System.nanoTime() > request.deadlineNanos()) {
                request.future()
                    .complete(BridgeCodec.error("timeout"));
                continue;
            }
            try {
                request.future()
                    .complete(dispatch(request));
            } catch (Throwable t) {
                request.future()
                    .complete(BridgeCodec.error("internal_error"));
            }
        }
    }

    /** 按操作名分发。 */
    private static String dispatch(BridgeRequest request) {
        if ("bindings".equals(request.op())) {
            return ConsoleProbe.listBindings(request.consoleId());
        }
        return BlockProber.probe(request.dim(), request.x(), request.y(), request.z());
    }

    /**
     * 清空队列，每个挂起请求都给同一个错误。
     *
     * @param code 错误码
     */
    static void drainWithError(String code) {
        BridgeRequest request;
        while ((request = QUEUE.poll()) != null) {
            request.future()
                .complete(BridgeCodec.error(code));
        }
    }
}

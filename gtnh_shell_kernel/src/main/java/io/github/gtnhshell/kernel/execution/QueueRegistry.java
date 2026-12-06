package io.github.gtnhshell.kernel.execution;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import io.github.gtnhshell.kernel.KernelMod;
import io.github.gtnhshell.kernel.console.ConsoleRegistry;
import io.github.gtnhshell.kernel.network.KernelChannel;
import io.github.gtnhshell.kernel.network.ResultMessage;

/**
 * 队列登记处：按令牌持有每个控制台的队列，每 tick 轮转推进，并在控制台消失时整队作废。
 *
 * <p>
 * 与 {@code ConsoleRegistry} 分工：那边管「令牌到控制台」，这边管「令牌到工单队列」。
 * 队列不挂在方块实体上，控制台因此完全不认识执行层，依赖只有一个方向。
 */
public final class QueueRegistry implements CompletionSink {

    /** 令牌到队列；只由主线程读写。 */
    private static final Map<String, ConsoleQueue> QUEUES = new HashMap<>();

    /**
     * 取该控制台的队列，没有就建一个。
     *
     * @param consoleId 控制台令牌
     * @return 队列
     */
    public static ConsoleQueue queue(String consoleId) {
        return QUEUES.computeIfAbsent(consoleId, ConsoleQueue::new);
    }

    /**
     * 该控制台的队列是否已满。
     *
     * @param consoleId 控制台令牌
     * @return 满为 true
     */
    public static boolean isBusy(String consoleId) {
        ConsoleQueue queue = QUEUES.get(consoleId);
        return queue != null && queue.isFull();
    }

    /**
     * 在全部队列里按请求号找正在跑的那一项。
     *
     * @param requestId 请求号
     * @return 找到的项；没有时为 null
     */
    public static QueueEntry findRunning(String requestId) {
        if (requestId == null) {
            return null;
        }
        for (ConsoleQueue queue : QUEUES.values()) {
            for (QueueEntry entry : queue.entries()) {
                if (entry.requestId()
                    .equals(requestId)) {
                    return entry;
                }
            }
        }
        return null;
    }

    /**
     * 取消一项正在跑的工作。
     *
     * @param requestId 请求号
     * @param consoleId 控制台令牌
     * @return 被取消的项；没有时为 null
     */
    public static QueueEntry cancel(String requestId, String consoleId) {
        ConsoleQueue queue = QUEUES.get(consoleId);
        return queue == null ? null : queue.remove(requestId);
    }

    /**
     * 某个控制台下正在跑的项。
     *
     * @param consoleId 控制台令牌
     * @return 只读列表
     */
    public static List<QueueEntry> runningByConsole(String consoleId) {
        ConsoleQueue queue = QUEUES.get(consoleId);
        List<QueueEntry> result = new ArrayList<>();
        if (queue != null) {
            result.addAll(queue.entries());
        }
        return result;
    }

    /**
     * 服务端每 tick 轮转推进所有队列。
     *
     * @param event tick 事件
     */
    @SubscribeEvent
    public void onTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        ResultTable.sweep();
        if (QUEUES.isEmpty()) {
            return;
        }
        TickBudget.begin();
        Iterator<Map.Entry<String, ConsoleQueue>> iterator = QUEUES.entrySet()
            .iterator();
        while (iterator.hasNext()) {
            if (TickBudget.exhausted()) {
                break;
            }
            Map.Entry<String, ConsoleQueue> item = iterator.next();
            ConsoleQueue queue = item.getValue();
            if (ConsoleRegistry.find(item.getKey()) == null) {
                queue.failAll("console_not_loaded", this);
                iterator.remove();
                continue;
            }
            queue.drain(System.nanoTime() + TickBudget.PER_CONSOLE_NANOS, this);
            if (queue.isEmpty()) {
                iterator.remove();
            }
        }
    }

    /**
     * 一项工作结束：存结果，并把结果回给发起它的玩家。
     *
     * @param entry   结束的项
     * @param payload 终态结果 JSON
     */
    @Override
    public void completed(QueueEntry entry, String payload) {
        ResultTable.put(ResultEntry.of(entry.requestId(), entry.consoleId(), payload));
        KernelChannel.sendToPlayer(findPlayer(entry.playerName()), new ResultMessage(entry.requestId(), payload));
        KernelMod.LOG.info(
            "[run] id={} console={} player={} bytes={}",
            entry.requestId(),
            entry.consoleId(),
            entry.playerName(),
            payload == null ? 0 : payload.length());
    }

    /** 按名字找当前在线的玩家；不在线返回 null。 */
    private static EntityPlayerMP findPlayer(String name) {
        MinecraftServer server = MinecraftServer.getServer();
        if (server == null || name == null) {
            return null;
        }
        return server.getConfigurationManager()
            .func_152612_a(name);
    }
}

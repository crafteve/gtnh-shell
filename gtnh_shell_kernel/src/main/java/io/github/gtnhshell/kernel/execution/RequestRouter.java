package io.github.gtnhshell.kernel.execution;

import java.util.List;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import io.github.gtnhshell.kernel.console.ConsoleRegistry;
import io.github.gtnhshell.kernel.console.TileConsole;
import io.github.gtnhshell.kernel.network.AcceptMessage;
import io.github.gtnhshell.kernel.network.KernelChannel;
import io.github.gtnhshell.kernel.network.RequestMessage;
import io.github.gtnhshell.kernel.network.ResultMessage;

/**
 * 收包落点：校验、查控制台、造操作器、入队、回受理；查询类操作当场作答。
 *
 * <p>
 * 它跑在主线程（原版收包就是在 tick 里分发的），所以这里可以直接读世界与控制台。
 * 所有校验都在造操作器之前完成，队列里不会出现半成品。
 */
public final class RequestRouter {

    private RequestRouter() {}

    /**
     * 处理一条请求。
     *
     * @param message 请求包
     * @param player  发包的玩家，为 null 时丢弃
     */
    public static void handle(RequestMessage message, EntityPlayerMP player) {
        if (message == null || player == null) {
            return;
        }
        if (message.version() != KernelChannel.VERSION) {
            reply(player, message.requestId(), ResultJson.failure("bridge_mismatch"));
            return;
        }
        JsonObject args;
        try {
            args = new JsonParser().parse(message.args())
                .getAsJsonObject();
        } catch (RuntimeException error) {
            reply(player, message.requestId(), ResultJson.failure("bad_argument"));
            return;
        }
        switch (message.op()) {
            case OpCode.LIST_BINDINGS:
            case OpCode.PROBE:
            case OpCode.LIST_ITEMS:
            case OpCode.FIND_ITEMS:
            case OpCode.MOVE:
            case OpCode.CLEAN:
            case OpCode.SET_CIRCUIT:
            case OpCode.COLLECT:
                enqueue(message, player, args);
                break;
            case OpCode.JOB_STATUS:
                answerJobStatus(message, player, args);
                break;
            case OpCode.JOB_CANCEL:
                answerJobCancel(message, player, args);
                break;
            case OpCode.JOB_LIST:
                answerJobList(message, player, args);
                break;
            default:
                reply(player, message.requestId(), ResultJson.failure("bad_op"));
        }
    }

    /** 只读操作：校验通过就入队，回受理。 */
    private static void enqueue(RequestMessage message, EntityPlayerMP player, JsonObject args) {
        String consoleId = string(args, "console");
        if (consoleId == null || consoleId.isEmpty()) {
            reply(player, message.requestId(), ResultJson.failure("bad_argument"));
            return;
        }
        TileConsole console = ConsoleRegistry.find(consoleId);
        if (console == null) {
            reply(player, message.requestId(), ResultJson.failure("console_not_loaded"));
            return;
        }
        World world = console.getWorldObj();
        if (world == null) {
            reply(player, message.requestId(), ResultJson.failure("console_not_loaded"));
            return;
        }
        TileEntity current = world.getTileEntity(console.xCoord, console.yCoord, console.zCoord);
        if (current != console) {
            ConsoleRegistry.unregister(console);
            reply(player, message.requestId(), ResultJson.failure("console_not_loaded"));
            return;
        }
        if (QueueRegistry.isBusy(consoleId)) {
            reply(player, message.requestId(), ResultJson.failure("busy"));
            return;
        }
        Operator operator = OperatorFactory.create(message.op(), consoleId, args);
        if (operator == null) {
            reply(player, message.requestId(), ResultJson.failure(isQueueOp(message.op()) ? "bad_argument" : "bad_op"));
            return;
        }
        QueueEntry entry = new QueueEntry(message.requestId(), consoleId, player.getCommandSenderName(), operator);
        if (!QueueRegistry.queue(consoleId)
            .add(entry)) {
            reply(player, message.requestId(), ResultJson.failure("busy"));
            return;
        }
        KernelChannel.sendToPlayer(player, new AcceptMessage(message.requestId()));
    }

    /** 查工单：先查结果表，再看还在不在队列里。 */
    private static void answerJobStatus(RequestMessage message, EntityPlayerMP player, JsonObject args) {
        String consoleId = string(args, "console");
        String jobId = string(args, "job");
        if (consoleId == null || jobId == null || jobId.isEmpty()) {
            reply(player, message.requestId(), ResultJson.failure("bad_argument"));
            return;
        }
        ResultEntry entry = ResultTable.get(jobId);
        if (entry != null) {
            if (!entry.consoleId()
                .equals(consoleId)) {
                reply(player, message.requestId(), ResultJson.failure("bad_request"));
                return;
            }
            reply(player, message.requestId(), entry.payload());
            return;
        }
        QueueEntry running = QueueRegistry.findRunning(jobId);
        if (running != null) {
            reply(
                player,
                message.requestId(),
                ResultJson.running(
                    jobId,
                    running.operator()
                        .progressJson()));
            return;
        }
        reply(player, message.requestId(), ResultJson.unknownJob(jobId));
    }

    /** 取消工单：在队列里就摘掉并记一条取消结果。 */
    private static void answerJobCancel(RequestMessage message, EntityPlayerMP player, JsonObject args) {
        String consoleId = string(args, "console");
        String jobId = string(args, "job");
        if (consoleId == null || jobId == null || jobId.isEmpty()) {
            reply(player, message.requestId(), ResultJson.failure("bad_argument"));
            return;
        }
        QueueEntry running = QueueRegistry.cancel(jobId, consoleId);
        if (running != null) {
            String payload = ResultJson.cancelled(
                jobId,
                running.operator()
                    .cancelPayloadJson());
            ResultTable.put(ResultEntry.of(jobId, consoleId, payload));
            reply(player, message.requestId(), payload);
            return;
        }
        ResultEntry entry = ResultTable.get(jobId);
        if (entry != null) {
            if (!entry.consoleId()
                .equals(consoleId)) {
                reply(player, message.requestId(), ResultJson.failure("bad_request"));
                return;
            }
            reply(player, message.requestId(), entry.payload());
            return;
        }
        reply(player, message.requestId(), ResultJson.unknownJob(jobId));
    }

    /** 列工单：队列里在跑的，加结果表里还没过期的。 */
    private static void answerJobList(RequestMessage message, EntityPlayerMP player, JsonObject args) {
        String consoleId = string(args, "console");
        if (consoleId == null || consoleId.isEmpty()) {
            reply(player, message.requestId(), ResultJson.failure("bad_argument"));
            return;
        }
        JsonObject root = new JsonObject();
        root.addProperty("state", ResultJson.DONE);
        root.addProperty("console", consoleId);
        JsonArray runningArray = new JsonArray();
        List<QueueEntry> running = QueueRegistry.runningByConsole(consoleId);
        for (QueueEntry entry : running) {
            JsonObject item = new JsonObject();
            item.addProperty("job", entry.requestId());
            item.addProperty("state", "queued");
            runningArray.add(item);
        }
        JsonArray completedArray = new JsonArray();
        for (ResultEntry entry : ResultTable.byConsole(consoleId)) {
            JsonObject item = new JsonObject();
            item.addProperty("job", entry.requestId());
            completedArray.add(item);
        }
        root.addProperty("runningCount", runningArray.size());
        root.add("running", runningArray);
        root.addProperty("completedCount", completedArray.size());
        root.add("completed", completedArray);
        reply(player, message.requestId(), root.toString());
    }

    /**
     * 该操作码是否由操作器完成。
     *
     * <p>
     * 用于区分失败原因：入队类操作器为 null 说明参数没通过校验，其余操作码为 null 说明
     * 客户端发了个未知操作。
     *
     * @param op 操作码
     * @return 由操作器完成为 true
     */
    private static boolean isQueueOp(int op) {
        return op == OpCode.LIST_BINDINGS || op == OpCode.PROBE
            || op == OpCode.LIST_ITEMS
            || op == OpCode.FIND_ITEMS
            || op == OpCode.MOVE
            || op == OpCode.CLEAN
            || op == OpCode.SET_CIRCUIT
            || op == OpCode.COLLECT;
    }

    /** 发一条结果回去。 */
    private static void reply(EntityPlayerMP player, String requestId, String payload) {
        KernelChannel.sendToPlayer(player, new ResultMessage(requestId, payload));
    }

    /** 取一个字符串参数。 */
    private static String string(JsonObject args, String name) {
        if (args == null || !args.has(name)
            || args.get(name)
                .isJsonNull()) {
            return null;
        }
        try {
            return args.get(name)
                .getAsString();
        } catch (RuntimeException error) {
            return null;
        }
    }
}

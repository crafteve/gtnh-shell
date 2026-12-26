package io.github.gtnhshell.kernel.bridge;

import net.minecraft.client.Minecraft;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import io.github.gtnhshell.kernel.KernelMod;
import io.github.gtnhshell.kernel.execution.OpCode;
import io.github.gtnhshell.kernel.execution.ResultJson;
import io.github.gtnhshell.kernel.network.KernelChannel;
import io.github.gtnhshell.kernel.network.RequestMessage;

/**
 * 对外门面：桥通过反射调这里，参数与返回都是原生类型。
 *
 * <p>
 * 静态初始化不许碰任何游戏类，桥在只装内核的环境里反射加载这个类时不能炸；
 * 游戏类只出现在方法体内。每个方法都在等一个网络往返，超时后按「已受理」与「未送达」
 * 分别给出发工单号与错误码。
 */
public final class KernelBridge {

    /** 等待结果的上限，留足余量给工具层五秒的硬上限。 */
    private static final long WAIT_MILLIS = 2000L;

    private KernelBridge() {}

    /**
     * 列出某个控制台的全部绑定。
     *
     * @param console 控制台令牌
     * @return 结果 JSON
     */
    public static String listBindings(String console) {
        JsonObject args = new JsonObject();
        args.addProperty("console", console);
        return send(OpCode.LIST_BINDINGS, args);
    }

    /**
     * 探一个方块。
     *
     * @param console 控制台令牌
     * @param target  绑定 id；按坐标探测时传空串
     * @param dim     坐标探测时的维度
     * @param x       坐标探测时的 x
     * @param y       坐标探测时的 y
     * @param z       坐标探测时的 z
     * @param depth   详细程度，summary / standard / full
     * @return 结果 JSON
     */
    public static String probe(String console, String target, int dim, int x, int y, int z, String depth) {
        JsonObject args = new JsonObject();
        args.addProperty("console", console);
        if (target != null && !target.isEmpty()) {
            args.addProperty("target", target);
        } else {
            args.addProperty("dim", dim);
            args.addProperty("x", x);
            args.addProperty("y", y);
            args.addProperty("z", z);
        }
        if (depth != null && !depth.isEmpty()) {
            args.addProperty("depth", depth);
        }
        return send(OpCode.PROBE, args);
    }

    /**
     * 列库存：目录视图或某个来源的明细。
     *
     * @param console 控制台令牌
     * @param target  all / bindings / ae / 绑定 id
     * @param channel item / fluid / all
     * @param merge   是否合并同名物品
     * @param nbt     是否按 NBT 拆组
     * @param offset  分页偏移
     * @param limit   每页条数，0 表示用默认值
     * @return 结果 JSON
     */
    public static String listItems(String console, String target, String channel, boolean merge, boolean nbt,
        int offset, int limit) {
        JsonObject args = new JsonObject();
        args.addProperty("console", console);
        if (target != null && !target.isEmpty()) {
            args.addProperty("target", target);
        }
        if (channel != null && !channel.isEmpty()) {
            args.addProperty("channel", channel);
        }
        args.addProperty("merge", merge);
        args.addProperty("nbt", nbt);
        args.addProperty("offset", offset);
        args.addProperty("limit", limit);
        return send(OpCode.LIST_ITEMS, args);
    }

    /**
     * 在库存里找东西：桥已经把查询词筛成 id 清单，这里只按 id 统计。
     *
     * @param console     控制台令牌
     * @param query       原始查询词，原样回显
     * @param matched     NEI 匹配到的 id 数
     * @param idsJson     id 清单的 JSON 数组文本
     * @param target      all / bindings / ae / 绑定 id
     * @param channel     item / fluid / all
     * @param merge       是否合并同名物品
     * @param nbt         是否按 NBT 拆组
     * @param offset      条目偏移
     * @param limit       每页条目数
     * @param sourceLimit 每个物品最多列几个来源
     * @return 结果 JSON
     */
    public static String findItems(String console, String query, int matched, String idsJson, String target,
        String channel, boolean merge, boolean nbt, int offset, int limit, int sourceLimit) {
        JsonObject args = new JsonObject();
        args.addProperty("console", console);
        args.addProperty("query", query);
        args.addProperty("matched", matched);
        try {
            args.add(
                "ids",
                new com.google.gson.JsonParser().parse(idsJson)
                    .getAsJsonArray());
        } catch (RuntimeException e) {
            return ResultJson.failure("bad_argument");
        }
        if (target != null && !target.isEmpty()) {
            args.addProperty("target", target);
        }
        if (channel != null && !channel.isEmpty()) {
            args.addProperty("channel", channel);
        }
        args.addProperty("merge", merge);
        args.addProperty("nbt", nbt);
        args.addProperty("offset", offset);
        args.addProperty("limit", limit);
        args.addProperty("sourceLimit", sourceLimit);
        return send(OpCode.FIND_ITEMS, args);
    }

    /** 兼容旧桥；未指定仓槽时同样只自动投未染色仓。新桥使用带颜色的重载。 */
    public static String move(String console, String from, String to, String item, long count, String nbt,
        String fromSlot, String toSlot, String fromHatch, String toHatch, int steps) {
        return move(console, from, to, item, count, nbt, fromSlot, toSlot, fromHatch, toHatch, null, steps);
    }

    /**
     * 搬东西：把一种物品或流体从来源搬到目标。
     *
     * @param console   控制台令牌
     * @param from      来源：绑定 id 或 ae
     * @param to        目标：绑定 id 或 ae
     * @param item      契约 id
     * @param count     数量；流体按 mB
     * @param nbt       NBT token，可为 null
     * @param fromSlot  来源槽位键（物品），可为 null
     * @param toSlot    目标槽位键（物品），可为 null
     * @param fromHatch 来源仓号（流体），可为 null
     * @param toHatch   目标仓号（流体），可为 null
     * @param toColor   多方块目标颜色，省略时由服务端按仓槽选择规则处理
     * @param steps     清单返回条数
     * @return 结果 JSON
     */
    public static String move(String console, String from, String to, String item, long count, String nbt,
        String fromSlot, String toSlot, String fromHatch, String toHatch, String toColor, int steps) {
        JsonObject args = new JsonObject();
        args.addProperty("console", console);
        args.addProperty("from", from);
        args.addProperty("to", to);
        args.addProperty("item", item);
        args.addProperty("count", count);
        if (nbt != null && !nbt.isEmpty()) {
            args.addProperty("nbt", nbt);
        }
        if (fromSlot != null && !fromSlot.isEmpty()) {
            args.addProperty("fromSlot", fromSlot);
        }
        if (toSlot != null && !toSlot.isEmpty()) {
            args.addProperty("toSlot", toSlot);
        }
        if (fromHatch != null && !fromHatch.isEmpty()) {
            args.addProperty("fromHatch", fromHatch);
        }
        if (toHatch != null && !toHatch.isEmpty()) {
            args.addProperty("toHatch", toHatch);
        }
        if (toColor != null) {
            args.addProperty("toColor", toColor);
        }
        args.addProperty("steps", steps);
        return send(OpCode.MOVE, args);
    }

    /**
     * 清场：把一台 GT 机器的输入输出槽与罐搬到网络或仓库。
     *
     * <p>
     * 跨 tick 时先回「已受理」，由调用方用 {@code job_status} 收尾；取消后只回 cancelled，
     * 不带已搬步骤，调用方应查现状后再决定是否重试。
     *
     * @param console    控制台令牌
     * @param from       来源绑定 id，必须是 GT 单方块或已成形的多方块控制器
     * @param to         目标绑定 id 或 ae；空串表示按缺省规则选
     * @param scope      items / fluids / both；空串表示 both
     * @param kindsLimit 种类上限，小于等于 0 用内核缺省
     * @param maxItem    单种物品上限，小于等于 0 用内核缺省
     * @param maxFluid   单种流体上限，小于等于 0 用内核缺省
     * @param steps      回执清单条数，负数为内核缺省
     * @return 结果 JSON
     */
    public static String clean(String console, String from, String to, String scope, int kindsLimit, long maxItem,
        long maxFluid, int steps) {
        JsonObject args = new JsonObject();
        args.addProperty("console", console);
        args.addProperty("from", from);
        if (to != null && !to.isEmpty()) {
            args.addProperty("to", to);
        }
        if (scope != null && !scope.isEmpty()) {
            args.addProperty("scope", scope);
        }
        if (kindsLimit > 0) {
            args.addProperty("kindsLimit", kindsLimit);
        }
        if (maxItem > 0L) {
            args.addProperty("maxItem", maxItem);
        }
        if (maxFluid > 0L) {
            args.addProperty("maxFluid", maxFluid);
        }
        if (steps >= 0) {
            args.addProperty("steps", steps);
        }
        return send(OpCode.CLEAN, args);
    }

    /**
     * 配电路：把一台 GT 机器的虚拟电路板槽统一设成同一号，或清空。
     *
     * <p>
     * 只碰 {@code getCircuitSlot()} 那一格：0 清空，1–24 写编程电路；真实物品与普通槽位不归这里管。
     *
     * @param console 控制台令牌
     * @param target  绑定 id
     * @param circuit 0–24；0 清空
     * @return 结果 JSON
     */
    public static String setCircuit(String console, String target, int circuit) {
        JsonObject args = new JsonObject();
        args.addProperty("console", console);
        args.addProperty("target", target);
        args.addProperty("circuit", circuit);
        return send(OpCode.SET_CIRCUIT, args);
    }

    /**
     * 值守收产物：机器运行中不停把产物搬走，直到机器停住。
     *
     * <p>
     * 跨 tick 时先回「已受理」，由调用方用 {@code job_status} 收尾；运行中查询会带回进度与已收清单。
     * 取消后回的是最后一次读到的现场，不再额外读世界。
     *
     * @param console    控制台令牌
     * @param target     目标机器绑定 id，必须是 GT 单方块或已成形的多方块控制器
     * @param to         目标绑定 id 或 ae；空串表示按缺省规则选
     * @param expectJson expect 名单的 JSON 数组文本，如 ["item:minecraft:iron_ingot:0"]；空串表示不检查
     * @param channel    item / fluid / all；空串表示 all
     * @param idleTicks  空闲判定（tick），小于等于 0 用内核缺省
     * @param stepsLimit 回执清单条数，负数用内核缺省
     * @return 结果 JSON
     */
    public static String collect(String console, String target, String to, String expectJson, String channel,
        int idleTicks, int stepsLimit) {
        JsonObject args = new JsonObject();
        args.addProperty("console", console);
        args.addProperty("target", target);
        if (to != null && !to.isEmpty()) {
            args.addProperty("to", to);
        }
        if (channel != null && !channel.isEmpty()) {
            args.addProperty("channel", channel);
        }
        if (expectJson != null && !expectJson.isEmpty()) {
            try {
                args.add(
                    "expect",
                    new JsonParser().parse(expectJson)
                        .getAsJsonArray());
            } catch (RuntimeException error) {
                // 名单在桥侧就已经不是数组了：不必惊动服务端，直接按参数错误回。
                return ResultJson.failure("bad_argument");
            }
        }
        if (idleTicks > 0) {
            args.addProperty("idleTicks", idleTicks);
        }
        if (stepsLimit >= 0) {
            args.addProperty("stepsLimit", stepsLimit);
        }
        return send(OpCode.COLLECT, args);
    }

    /**
     * 查询一张工单。
     *
     * @param console 控制台令牌
     * @param job     工单号
     * @return 结果 JSON
     */
    public static String jobStatus(String console, String job) {
        JsonObject args = new JsonObject();
        args.addProperty("console", console);
        args.addProperty("job", job);
        return send(OpCode.JOB_STATUS, args);
    }

    /**
     * 取消一张工单。
     *
     * @param console 控制台令牌
     * @param job     工单号
     * @return 结果 JSON
     */
    public static String jobCancel(String console, String job) {
        JsonObject args = new JsonObject();
        args.addProperty("console", console);
        args.addProperty("job", job);
        return send(OpCode.JOB_CANCEL, args);
    }

    /**
     * 列出某个控制台下的工单。
     *
     * @param console 控制台令牌
     * @return 结果 JSON
     */
    public static String jobList(String console) {
        JsonObject args = new JsonObject();
        args.addProperty("console", console);
        return send(OpCode.JOB_LIST, args);
    }

    /** 组包、发送、等待，按结果形态给出终态、工单号或错误码。 */
    private static String send(int op, JsonObject args) {
        try {
            Minecraft minecraft = Minecraft.getMinecraft();
            if (KernelChannel.channel() == null || minecraft == null || minecraft.thePlayer == null) {
                return ResultJson.failure("no_server");
            }
            if (minecraft.isGamePaused()) {
                return ResultJson.failure("game_paused");
            }
            String requestId = PendingRequests.nextId();
            PendingRequests.Wait wait = PendingRequests.begin(requestId);
            KernelChannel.sendToServer(new RequestMessage(KernelChannel.VERSION, requestId, op, args.toString()));
            String payload = PendingRequests.await(wait, WAIT_MILLIS);
            boolean accepted = wait.accepted;
            PendingRequests.forget(requestId);
            if (payload != null && !payload.isEmpty()) {
                return payload;
            }
            if (accepted) {
                return ResultJson.running(requestId);
            }
            return ResultJson.failure("timeout");
        } catch (Throwable error) {
            KernelMod.LOG.error("桥调用失败：op=" + op, error);
            return ResultJson.failure("internal_error");
        }
    }
}

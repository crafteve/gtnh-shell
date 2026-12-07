package io.github.gtnhshell.kernel.execution.operator;

import com.google.gson.JsonObject;

import io.github.gtnhshell.kernel.execution.Operator;
import io.github.gtnhshell.kernel.inventory.InventoryJson;
import io.github.gtnhshell.kernel.inventory.InventoryReader;
import io.github.gtnhshell.kernel.inventory.InventorySource;

/**
 * 列库存：目录视图给「每个来源有多少」，明细视图给「一个来源里有什么」。
 *
 * <p>
 * 分片推进：{@link InventoryReader} 每 tick 只读固定数量的来源，读完再投影。绑定表可能有
 * 上百条，一口气读完会顶穿 tick 预算。
 */
public final class ListItemsOperator implements Operator {

    /** 控制台令牌。 */
    private final String consoleId;

    /** 目标：all / bindings / ae / 绑定 id。 */
    private final String target;

    /** 通道：item / fluid / all。 */
    private final String channel;

    /** 是否合并同名物品。 */
    private final boolean merge;

    /** 是否按 NBT 拆组。 */
    private final boolean nbt;

    /** 分页偏移。 */
    private final int offset;

    /** 每页条数，0 表示用视图默认值。 */
    private final int limit;

    /** 读取器，首次推进时创建。 */
    private InventoryReader reader;

    /** 结果文本。 */
    private String payload;

    /** 失败码。 */
    private String failureCode;

    private ListItemsOperator(String consoleId, String target, String channel, boolean merge, boolean nbt, int offset,
        int limit) {
        this.consoleId = consoleId;
        this.target = target;
        this.channel = channel;
        this.merge = merge;
        this.nbt = nbt;
        this.offset = offset;
        this.limit = limit;
    }

    /**
     * 按参数造一个操作器。
     *
     * @param consoleId 控制台令牌
     * @param args      请求参数
     * @return 操作器；参数不合法时为 null
     */
    public static ListItemsOperator of(String consoleId, JsonObject args) {
        String target = string(args, "target", "all");
        String channel = string(args, "channel", "all");
        if (!"item".equals(channel) && !"fluid".equals(channel) && !"all".equals(channel)) {
            return null;
        }
        Boolean merge = bool(args, "merge");
        Boolean nbt = bool(args, "nbt");
        Integer offset = integer(args, "offset");
        Integer limit = integer(args, "limit");
        if (offset == null || offset < 0 || limit == null || limit < 0) {
            return null;
        }
        return new ListItemsOperator(
            consoleId,
            target,
            channel,
            merge == null || merge,
            nbt != null && nbt,
            offset,
            limit);
    }

    @Override
    public Outcome step() {
        if (failureCode != null) {
            return Outcome.FAILED;
        }
        if (payload != null) {
            return Outcome.DONE;
        }
        if ("ae".equals(target)) {
            // ME 网络节点还没接入，明确报离线而不是给空列表。
            failureCode = "ae_offline";
            return Outcome.FAILED;
        }
        if (reader == null) {
            reader = new InventoryReader(consoleId, target, merge, nbt);
            if (reader.failureCode() != null) {
                failureCode = reader.failureCode();
                return Outcome.FAILED;
            }
        }
        if (!reader.step()) {
            return Outcome.CONTINUE;
        }
        String projected = project();
        if (projected == null) {
            return Outcome.FAILED;
        }
        payload = projected;
        return Outcome.DONE;
    }

    /**
     * 按视图投影。
     *
     * @return JSON；找不到指定绑定时为 null，同时写入失败码
     */
    private String project() {
        boolean directory = "all".equals(target) || "bindings".equals(target);
        if (directory) {
            return InventoryJson.directory(target, channel, reader.sources(), offset, limit)
                .toString();
        }
        if (reader.sources()
            .isEmpty()) {
            failureCode = "bad_target";
            return null;
        }
        InventorySource source = reader.sources()
            .get(0);
        return InventoryJson.detail(target, channel, source, offset, limit)
            .toString();
    }

    @Override
    public String payloadJson() {
        return payload;
    }

    @Override
    public String failureCode() {
        return failureCode;
    }

    /** 取字符串参数。 */
    private static String string(JsonObject args, String name, String fallback) {
        if (args == null || !args.has(name)
            || args.get(name)
                .isJsonNull()) {
            return fallback;
        }
        try {
            return args.get(name)
                .getAsString();
        } catch (RuntimeException e) {
            return fallback;
        }
    }

    /** 取布尔参数；缺省或类型不对返回 null。 */
    private static Boolean bool(JsonObject args, String name) {
        if (args == null || !args.has(name)
            || args.get(name)
                .isJsonNull()) {
            return null;
        }
        try {
            return args.get(name)
                .getAsBoolean();
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** 取整数参数；缺省或类型不对返回 null。 */
    private static Integer integer(JsonObject args, String name) {
        if (args == null || !args.has(name)
            || args.get(name)
                .isJsonNull()) {
            return null;
        }
        try {
            return args.get(name)
                .getAsInt();
        } catch (RuntimeException e) {
            return null;
        }
    }
}

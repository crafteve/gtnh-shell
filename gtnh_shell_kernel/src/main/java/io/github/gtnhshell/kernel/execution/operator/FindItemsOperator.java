package io.github.gtnhshell.kernel.execution.operator;

import java.util.ArrayList;
import java.util.List;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import io.github.gtnhshell.kernel.execution.Operator;
import io.github.gtnhshell.kernel.inventory.InventoryJson;
import io.github.gtnhshell.kernel.inventory.InventoryReader;

/**
 * 在库存里找东西：输入是一批契约 id，输出是每个 id 在各来源里的数量。
 *
 * <p>
 * 内核不做任何字符串匹配——名字、正则、语言都在桥那侧算完了，这里只认 id。这样专用服
 * 只有英文也不会影响中文搜索。
 *
 * <p>
 * 与列库存共用读取与分片：绑定表可能有上百条，不能一次读完。
 */
public final class FindItemsOperator implements Operator {

    /** 单次最多接受的 id 数。 */
    private static final int MAX_IDS = 200;

    /** 控制台令牌。 */
    private final String consoleId;

    /** 原始查询词，原样回显。 */
    private final String query;

    /** NEI 匹配到的 id 数。 */
    private final int matched;

    /** 目标 id 清单。 */
    private final List<String> ids;

    /** 目标：all / bindings / ae / 绑定 id。 */
    private final String target;

    /** 通道。 */
    private final String channel;

    /** 是否合并同名物品。 */
    private final boolean merge;

    /** 是否按 NBT 拆组。 */
    private final boolean nbt;

    /** 条目偏移。 */
    private final int offset;

    /** 每页条目数。 */
    private final int limit;

    /** 每个物品最多列几个来源。 */
    private final int sourceLimit;

    /** 读取器。 */
    private InventoryReader reader;

    /** 结果文本。 */
    private String payload;

    /** 失败码。 */
    private String failureCode;

    private FindItemsOperator(String consoleId, String query, int matched, List<String> ids, String target,
        String channel, boolean merge, boolean nbt, int offset, int limit, int sourceLimit) {
        this.consoleId = consoleId;
        this.query = query;
        this.matched = matched;
        this.ids = ids;
        this.target = target;
        this.channel = channel;
        this.merge = merge;
        this.nbt = nbt;
        this.offset = offset;
        this.limit = limit;
        this.sourceLimit = sourceLimit;
    }

    /**
     * 按参数造一个操作器。
     *
     * @param consoleId 控制台令牌
     * @param args      请求参数
     * @return 操作器；参数不合法时为 null
     */
    public static FindItemsOperator of(String consoleId, JsonObject args) {
        if (args == null || !args.has("ids")) {
            return null;
        }
        List<String> ids = new ArrayList<>();
        try {
            JsonArray array = args.getAsJsonArray("ids");
            if (array == null) {
                return null;
            }
            for (JsonElement element : array) {
                if (element == null || element.isJsonNull()) {
                    continue;
                }
                String id = element.getAsString();
                if (id != null && !id.isEmpty()) {
                    ids.add(id);
                }
            }
        } catch (RuntimeException e) {
            return null;
        }
        if (ids.isEmpty() || ids.size() > MAX_IDS) {
            return null;
        }
        String query = string(args, "query", "");
        String target = string(args, "target", "all");
        String channel = string(args, "channel", "all");
        if (!"item".equals(channel) && !"fluid".equals(channel) && !"all".equals(channel)) {
            return null;
        }
        Boolean merge = bool(args, "merge");
        Boolean nbt = bool(args, "nbt");
        Integer matched = integer(args, "matched");
        Integer offset = integer(args, "offset");
        Integer limit = integer(args, "limit");
        Integer sourceLimit = integer(args, "sourceLimit");
        if (offset == null || offset < 0 || limit == null || limit < 0) {
            return null;
        }
        return new FindItemsOperator(
            consoleId,
            query,
            matched == null ? 0 : matched,
            ids,
            target,
            channel,
            merge == null || merge,
            nbt != null && nbt,
            offset,
            limit,
            sourceLimit == null ? 0 : sourceLimit);
    }

    @Override
    public Outcome step() {
        if (failureCode != null) {
            return Outcome.FAILED;
        }
        if (payload != null) {
            return Outcome.DONE;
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
        if (reader.failureCode() != null) {
            failureCode = reader.failureCode();
            return Outcome.FAILED;
        }
        payload = InventoryJson.find(query, matched, reader.sources(), ids, channel, offset, limit, sourceLimit)
            .toString();
        return Outcome.DONE;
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

    /** 取布尔参数。 */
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

    /** 取整数参数。 */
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

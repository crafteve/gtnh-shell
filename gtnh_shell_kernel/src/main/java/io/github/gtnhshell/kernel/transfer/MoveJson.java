package io.github.gtnhshell.kernel.transfer;

import java.util.List;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import io.github.gtnhshell.kernel.quantity.Quantity;

/**
 * 搬运结果的 JSON 投影：只拼装，不做判断。
 *
 * <p>
 * 一味对齐 {@code InventoryJson} 的写法：条目按固定顺序、字段要么给要么不给，不用 {@code null}
 * 占位。任一端是 ME 网络时，该端的位置字段整个不出现——AE 没有槽，给一个占位只会让人猜。
 */
public final class MoveJson {

    /** ME 网络的固定 id。 */
    private static final String AE = "ae";

    private MoveJson() {}

    /**
     * 成功结果。
     *
     * @param request  请求
     * @param result   执行结果
     * @param from     来源视图
     * @param to       目标视图
     * @param itemName 物品显示名
     * @return JSON
     */
    public static JsonObject success(MoveRequest request, MoveResult result, EndpointView from, EndpointView to,
        String itemName) {
        JsonObject root = new JsonObject();
        root.addProperty("state", "done");
        root.add("from", endpointJson(from.id(), from.name()));
        root.add("to", endpointJson(to.id(), to.name()));
        JsonObject item = new JsonObject();
        item.addProperty("id", request.itemId());
        item.addProperty("name", itemName == null || itemName.isEmpty() ? request.itemId() : itemName);
        if (request.nbt() != null && !request.nbt()
            .isEmpty()) {
            item.addProperty("nbt", request.nbt());
        }
        root.add("item", item);
        root.add("moved", Quantity.json(result.moved()));
        root.add("sourceLeft", Quantity.json(result.sourceLeft()));
        addSteps(root, request, result.steps(), request.stepsLimit());
        return root;
    }

    /**
     * 失败结果。
     *
     * <p>
     * 失败也带搬了多少：部分步骤成功时 {@code moved} 大于 0，调用方重试前必须先看这里。
     *
     * @param code       错误码
     * @param requested  请求数量
     * @param available  来源可用量
     * @param capacity   目标容量
     * @param moved      已搬运量
     * @param sourceLeft 来源剩余量
     * @return JSON
     */
    public static JsonObject failure(String code, long requested, long available, long capacity, long moved,
        long sourceLeft) {
        return failure(code, requested, available, capacity, moved, sourceLeft, List.of());
    }

    /**
     * 带颜色冲突候选的失败结果。
     *
     * @param code        错误码
     * @param requested   请求数量
     * @param available   来源可用量
     * @param capacity    目标容量
     * @param moved       已搬运量
     * @param sourceLeft  来源剩余量
     * @param hatchColors 可选的仓与颜色
     * @return JSON
     */
    public static JsonObject failure(String code, long requested, long available, long capacity, long moved,
        long sourceLeft, List<HatchColor> hatchColors) {
        JsonObject root = new JsonObject();
        root.add("requested", Quantity.json(requested));
        root.add("available", Quantity.json(available));
        root.add("capacity", Quantity.json(capacity));
        root.add("moved", Quantity.json(moved));
        root.add("sourceLeft", Quantity.json(sourceLeft));
        if (hatchColors != null && !hatchColors.isEmpty()) {
            JsonArray options = new JsonArray();
            for (HatchColor hatchColor : hatchColors) {
                JsonObject option = new JsonObject();
                option.addProperty("hatch", hatchColor.hatch());
                option.addProperty("color", hatchColor.color());
                options.add(option);
            }
            root.add("hatchColors", options);
        }
        return root;
    }

    /**
     * 失败结果（尚未开始搬运时用，搬了多少记为 0）。
     *
     * @param code      错误码
     * @param requested 请求数量
     * @param available 来源可用量
     * @param capacity  目标容量
     * @return JSON
     */
    public static JsonObject failure(String code, long requested, long available, long capacity) {
        return failure(code, requested, available, capacity, 0L, 0L);
    }

    /** 端点摘要。 */
    private static JsonObject endpointJson(String id, String name) {
        JsonObject json = new JsonObject();
        json.addProperty("id", id);
        json.addProperty("name", name);
        return json;
    }

    /** 清单：受 stepsLimit 控制，超出时截断并给总数。 */
    private static void addSteps(JsonObject root, MoveRequest request, List<MovePlan.Step> steps, int stepsLimit) {
        int limit = Math.max(0, Math.min(stepsLimit, 200));
        JsonArray array = new JsonArray();
        if (limit > 0) {
            for (int index = 0; index < steps.size() && index < limit; index++) {
                array.add(stepJson(request, steps.get(index)));
            }
        }
        root.add("steps", array);
        root.addProperty("stepsTotal", steps.size());
        root.addProperty("stepsTruncated", limit > 0 && steps.size() > limit);
    }

    /** 一条清单。 */
    private static JsonObject stepJson(MoveRequest request, MovePlan.Step step) {
        JsonObject json = new JsonObject();
        if (request.fluid()) {
            // 流体按仓寻址：多方块的键是 h1 这种仓号，单方块是 fluid。只有仓号才值得写出来。
            if (!AE.equals(request.fromId()) && isHatch(step.fromKey())) {
                json.addProperty("fromHatch", step.fromKey());
            }
            if (!AE.equals(request.toId()) && isHatch(step.toKey())) {
                json.addProperty("toHatch", step.toKey());
            }
            json.add("amount", Quantity.json(step.amount()));
            return json;
        }
        if (!AE.equals(request.fromId())) {
            json.addProperty("fromSlot", step.fromKey());
        }
        if (!AE.equals(request.toId())) {
            json.addProperty("toSlot", step.toKey());
        }
        json.add("count", Quantity.json(step.amount()));
        return json;
    }

    /** 位置键是不是多方块的仓。 */
    private static boolean isHatch(String key) {
        return key != null && key.startsWith("h-");
    }

    /**
     * 供内部拼装 warning 列表用。
     *
     * @param values 文本
     * @return 数组
     */
    static JsonArray arrayOf(List<String> values) {
        JsonArray array = new JsonArray();
        for (String value : values) {
            array.add(new JsonPrimitive(value));
        }
        return array;
    }
}

package io.github.gtnhshell.kernel.transfer;

import java.util.List;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import io.github.gtnhshell.kernel.quantity.Quantity;

/**
 * 清场回执的 JSON 投影：只拼装，不做判断。
 *
 * <p>
 * 字段与搬运回执保持同一套命名；清单与截断规则由 {@link StepRow} 统一实现，
 * 与值守收产物共用，避免两份回执各写一遍。
 */
public final class CleanJson {

    private CleanJson() {}

    /**
     * 成功回执。
     *
     * @param from       来源 id
     * @param targets    目标 id 列表
     * @param steps      已执行的步骤
     * @param skipped    被跳过的仓
     * @param stepsLimit 清单返回条数
     * @param movedItems 搬走的物品件数
     * @param movedFluid 搬走的流体量
     * @return JSON
     */
    public static JsonObject success(String from, List<String> targets, List<StepRow> steps, List<SkipRow> skipped,
        int stepsLimit, long movedItems, long movedFluid) {
        JsonObject root = new JsonObject();
        root.addProperty("state", "done");
        root.addProperty("from", from);
        root.add("targets", arrayOfStrings(targets));
        StepRow.appendTo(root, steps, stepsLimit);
        addSkipped(root, skipped);
        root.add("movedItems", Quantity.json(movedItems));
        root.add("movedFluid", Quantity.json(movedFluid));
        return root;
    }

    /**
     * 失败回执。
     *
     * <p>
     * 只给明细；{@code state} 与 {@code code} 由结果信封统一写。
     *
     * @param code     失败码
     * @param from     来源 id
     * @param steps    已完成的步骤
     * @param skipped  被跳过的仓
     * @param failedAt 失败发生在第几步（从零开始）
     * @return JSON
     */
    public static JsonObject failure(String code, String from, List<StepRow> steps, List<SkipRow> skipped,
        int failedAt) {
        JsonObject root = new JsonObject();
        root.addProperty("code", code);
        root.addProperty("from", from);
        StepRow.appendTo(root, steps, steps.size());
        addSkipped(root, skipped);
        root.addProperty("failedAt", failedAt);
        return root;
    }

    /** 跳过清单。 */
    private static void addSkipped(JsonObject root, List<SkipRow> skipped) {
        JsonArray array = new JsonArray();
        for (SkipRow row : skipped) {
            JsonObject json = new JsonObject();
            json.addProperty("hatch", row.hatch());
            json.addProperty("reason", row.reason());
            array.add(json);
        }
        root.add("skipped", array);
    }

    /** 字符串数组。 */
    private static JsonArray arrayOfStrings(List<String> values) {
        JsonArray array = new JsonArray();
        for (String value : values) {
            array.add(new JsonPrimitive(value));
        }
        return array;
    }

    /**
     * 一个被跳过的仓。
     *
     * @param hatch  仓 id
     * @param reason 跳过原因
     */
    public record SkipRow(String hatch, String reason) {}
}

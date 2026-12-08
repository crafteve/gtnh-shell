package io.github.gtnhshell.kernel.transfer;

import java.util.List;
import java.util.Objects;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import io.github.gtnhshell.kernel.quantity.Quantity;

/**
 * 清场回执的 JSON 投影：只拼装，不做判断。
 *
 * <p>
 * 字段与搬运回执保持同一套命名；清单受 {@code stepsLimit} 控制，超出时截断并给总数，
 * 防止一次大机器把结果表撑爆。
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
        addSteps(root, steps, stepsLimit);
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
        addSteps(root, steps, steps.size());
        addSkipped(root, skipped);
        root.addProperty("failedAt", failedAt);
        return root;
    }

    /** 清单：受上限控制，超出时截断并给总数。 */
    private static void addSteps(JsonObject root, List<StepRow> steps, int stepsLimit) {
        int limit = Math.max(0, Math.min(stepsLimit, CleanLimits.MAX_STEPS_LIMIT));
        JsonArray array = new JsonArray();
        if (limit > 0) {
            for (int index = 0; index < steps.size() && index < limit; index++) {
                array.add(stepJson(steps.get(index)));
            }
        }
        root.add("steps", array);
        root.addProperty("stepsTotal", steps.size());
        root.addProperty("stepsTruncated", limit > 0 && steps.size() > limit);
    }

    /** 一条步骤：电路行给改前改后，物品/流体行给目标与数量。 */
    private static JsonObject stepJson(StepRow step) {
        JsonObject json = new JsonObject();
        json.addProperty("kind", step.kind());
        json.addProperty("id", step.id());
        if ("circuit".equals(step.kind())) {
            if (step.previous() != null) {
                json.addProperty("previous", step.previous());
            }
            if (step.current() != null) {
                json.addProperty("current", step.current());
            }
            json.addProperty("changed", !Objects.equals(step.previous(), step.current()));
            return json;
        }
        if (step.nbt() != null && !step.nbt()
            .isEmpty()) {
            json.addProperty("nbt", step.nbt());
        }
        json.addProperty("to", step.target());
        json.add("requested", Quantity.json(step.requested()));
        json.add("moved", Quantity.json(step.moved()));
        return json;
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
     * 一条已执行的步骤。
     *
     * <p>
     * {@code kind} 为 item/fluid 时用 target/requested/moved；为 circuit 时用 previous/current，
     * 其余字段没有意义，调用方传 null 与 0。
     *
     * @param kind      内容类型：item / fluid / circuit
     * @param id        契约 id 或仓 id
     * @param nbt       NBT token，可为 null
     * @param target    目标 id，可为 null
     * @param requested 请求量
     * @param moved     实际搬运量
     * @param previous  改前电路号，可为 null
     * @param current   改后电路号，可为 null
     */
    public record StepRow(String kind, String id, String nbt, String target, long requested, long moved,
        Integer previous, Integer current) {}

    /**
     * 一个被跳过的仓。
     *
     * @param hatch  仓 id
     * @param reason 跳过原因
     */
    public record SkipRow(String hatch, String reason) {}
}

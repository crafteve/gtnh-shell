package io.github.gtnhshell.kernel.transfer;

import java.util.List;
import java.util.Objects;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import io.github.gtnhshell.kernel.quantity.Quantity;

/**
 * 一条已执行的步骤，以及它在回执里的投影。
 *
 * <p>
 * 清场与值守收产物共用这一份：行字段与清单截断只写一次。{@code kind} 为 item/fluid 时用
 * target/requested/moved，为 circuit 时用 previous/current；其余字段没有意义，调用方传 null 与 0。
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
public record StepRow(String kind, String id, String nbt, String target, long requested, long moved, Integer previous,
    Integer current) {

    /**
     * 把清单写进回执：受上限控制，超出时截断并给总数。
     *
     * <p>
     * {@code stepsLimit} 小于等于 0 表示不列明细，但总数照给；超过
     * {@link CleanLimits#MAX_STEPS_LIMIT} 时按上限截断，防止一次大机器把结果表撑爆。
     *
     * @param root       回执根对象
     * @param steps      已执行的步骤
     * @param stepsLimit 最多列几条
     */
    public static void appendTo(JsonObject root, List<StepRow> steps, int stepsLimit) {
        appendTo(root, steps, stepsLimit, steps.size());
    }

    /** 值守只保存前几笔明细，总数必须取自完整账本。 */
    static void appendTo(JsonObject root, List<StepRow> steps, int stepsLimit, int total) {
        int limit = Math.max(0, Math.min(stepsLimit, CleanLimits.MAX_STEPS_LIMIT));
        JsonArray array = new JsonArray();
        if (limit > 0) {
            for (int index = 0; index < steps.size() && index < limit; index++) {
                array.add(json(steps.get(index)));
            }
        }
        root.add("steps", array);
        root.addProperty("stepsTotal", total);
        root.addProperty("stepsTruncated", limit > 0 && total > limit);
    }

    /** 一条步骤：电路行给改前改后，物品/流体行给目标与数量。 */
    private static JsonObject json(StepRow step) {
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
}

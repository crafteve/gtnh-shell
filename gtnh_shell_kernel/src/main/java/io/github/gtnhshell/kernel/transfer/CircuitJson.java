package io.github.gtnhshell.kernel.transfer;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

/**
 * 配电路回执的 JSON 投影：只拼装，不做判断。
 *
 * <p>
 * 字段与搬运/清场保持同一套命名；空槽不给 previous/current 字段，不用 null 占位。
 */
public final class CircuitJson {

    private CircuitJson() {}

    /**
     * 成功回执。
     *
     * @param result 结果
     * @return JSON
     */
    public static JsonObject success(CircuitResult result) {
        JsonObject root = fill(result);
        root.addProperty("state", "done");
        root.addProperty("changedCount", result.changedCount());
        return root;
    }

    /**
     * 失败回执：保留已经写好的槽，调用方据此判断现场。
     *
     * @param result 结果
     * @return JSON
     */
    public static JsonObject failure(CircuitResult result) {
        JsonObject root = fill(result);
        root.addProperty("code", result.failureCode() == null ? "internal_error" : result.failureCode());
        return root;
    }

    /** 公共字段。 */
    private static JsonObject fill(CircuitResult result) {
        JsonObject root = new JsonObject();
        root.addProperty("target", result.target());
        root.addProperty("circuit", result.circuit());
        if (result.kind() != null) {
            root.addProperty("kind", result.kind());
        }
        JsonArray rows = new JsonArray();
        for (CircuitResult.Row row : result.rows()) {
            JsonObject item = new JsonObject();
            item.addProperty("id", row.hatchId());
            if (row.previous() != null) {
                item.addProperty("previous", row.previous());
            }
            if (row.current() != null) {
                item.addProperty("current", row.current());
            }
            item.addProperty("changed", row.changed());
            rows.add(item);
        }
        root.add("hatches", rows);
        JsonArray skipped = new JsonArray();
        for (CircuitResult.SkipRow row : result.skipped()) {
            JsonObject item = new JsonObject();
            item.addProperty("id", row.hatchId());
            item.addProperty("reason", row.reason());
            skipped.add(item);
        }
        root.add("skipped", skipped);
        return root;
    }
}

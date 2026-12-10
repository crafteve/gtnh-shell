package io.github.gtnhshell.kernel.transfer;

import java.util.List;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import io.github.gtnhshell.kernel.quantity.Quantity;

/**
 * 值守收产物回执的 JSON 投影：只拼装，不做判断。
 *
 * <p>
 * {@code state} 与 {@code job} 归结果信封管：完成回执自带 {@code state:"done"}，失败与取消只给明细，
 * 由 {@code ResultJson} 统一补。字段命名与探针的 {@code state} 保持一套，免得同一个词两种写法。
 *
 * <p>
 * 输入快照只出现在终态与取消回执里：它是给 AI 定位「料用完了」还是「机器卡住」用的，
 * 长任务里每一步都扫一遍输入没有意义。
 */
public final class CollectJson {

    /** 输入快照最多列多少种。 */
    public static final int INPUTS_LIMIT = 20;

    private CollectJson() {}

    /**
     * 一台机器在现场的读数。
     *
     * @param phase         阶段：running、blocked 或 idle
     * @param progressNow   当前进度
     * @param progressTotal 总进度
     * @param check         配方检查结果 id，可为 null
     * @param shutdown      停机原因，可为 null
     * @param circuit       统一电路号；单方块自身槽位、多方块各仓一致时的值，否则 null
     * @param circuits      多方块各电路仓的值；单方块时为空
     */
    public record Machine(String phase, int progressNow, int progressTotal, String check, String shutdown,
        Integer circuit, List<Circuit> circuits) {}

    /**
     * 一个电路仓的当前值。
     *
     * @param hatch   仓 id
     * @param circuit 电路号，可为 null
     */
    public record Circuit(String hatch, Integer circuit) {}

    /**
     * 终态回执的现场，四种回执共用。
     *
     * @param reason     结束原因
     * @param detail     更精确的世界层码；只有粗分类时才有，可为 null
     * @param machine    机器读数，可为 null
     * @param rounds     已收笔数
     * @param inputs     输入侧快照
     * @param collected  已收清单
     * @param unexpected 名单外清单
     * @param steps      已执行的搬运步骤
     * @param stepsLimit 清单返回条数
     */
    public record Scene(String reason, String detail, Machine machine, int rounds, List<CollectTally.Row> inputs,
        List<CollectTally.Row> collected, List<CollectTally.Row> unexpected, List<StepRow> steps, int stepsLimit) {}

    /**
     * 运行中回执。
     *
     * @param machine        机器读数，可为 null（还没读到过）
     * @param rounds         已收笔数
     * @param collected      已收清单
     * @param unexpected     名单外清单
     * @param idleTicks      当前空闲计数
     * @param elapsedSeconds 已运行秒数
     * @return JSON
     */
    public static JsonObject running(Machine machine, int rounds, List<CollectTally.Row> collected,
        List<CollectTally.Row> unexpected, int idleTicks, long elapsedSeconds) {
        JsonObject root = new JsonObject();
        root.addProperty("rounds", rounds);
        addRows(root, "collected", collected);
        addRows(root, "unexpected", unexpected);
        addMachine(root, machine, false);
        root.addProperty("idleTicks", idleTicks);
        root.addProperty("elapsedSeconds", elapsedSeconds);
        return root;
    }

    /**
     * 完成回执。
     *
     * @param scene 现场
     * @return JSON
     */
    public static JsonObject done(Scene scene) {
        return project("done", scene);
    }

    /**
     * 失败回执。
     *
     * <p>
     * 只给明细；{@code state} 与 {@code code} 由结果信封统一写。
     *
     * @param scene 现场
     * @return JSON
     */
    public static JsonObject failure(Scene scene) {
        return project(null, scene);
    }

    /**
     * 取消回执的明细。
     *
     * <p>
     * 不带 {@code state}：取消是结果信封的语义，这里只回答「取消时现场是什么样」。
     *
     * @param scene 现场
     * @return JSON
     */
    public static JsonObject cancelled(Scene scene) {
        return project(null, scene);
    }

    /** 终态回执的公共部分。 */
    private static JsonObject project(String state, Scene scene) {
        JsonObject root = new JsonObject();
        if (state != null) {
            root.addProperty("state", state);
        }
        root.addProperty("reason", scene.reason());
        if (scene.detail() != null) {
            root.addProperty("detail", scene.detail());
        }
        root.addProperty("rounds", scene.rounds());
        addInputs(root, scene.inputs());
        addRows(root, "collected", scene.collected());
        addRows(root, "unexpected", scene.unexpected());
        addMachine(root, scene.machine(), true);
        root.addProperty(
            "stepCount",
            scene.steps()
                .size());
        StepRow.appendTo(root, scene.steps(), scene.stepsLimit());
        return root;
    }

    /** 输入快照：最多列 {@link #INPUTS_LIMIT} 种，超出时截断并给真实种数。 */
    private static void addInputs(JsonObject root, List<CollectTally.Row> inputs) {
        JsonArray array = new JsonArray();
        for (int index = 0; index < inputs.size() && index < INPUTS_LIMIT; index++) {
            array.add(row(inputs.get(index)));
        }
        root.add("inputs", array);
        root.addProperty("inputsTotal", inputs.size());
        root.addProperty("inputsTruncated", inputs.size() > INPUTS_LIMIT);
    }

    /** 账目清单：空清单也写成数组，免得调用方每次都要判有没有这个键。 */
    private static void addRows(JsonObject root, String name, List<CollectTally.Row> rows) {
        JsonArray array = new JsonArray();
        for (CollectTally.Row item : rows) {
            array.add(row(item));
        }
        root.add(name, array);
    }

    /** 一条账目。 */
    private static JsonObject row(CollectTally.Row row) {
        JsonObject json = new JsonObject();
        json.addProperty("kind", row.kind());
        json.addProperty("id", row.id());
        if (row.name() != null && !row.name()
            .isEmpty()) {
            json.addProperty("name", row.name());
        }
        json.add("count", Quantity.json(row.count()));
        return json;
    }

    /**
     * 机器读数。
     *
     * @param scene 是否终态：运行中给进度，终态给停机原因与电路
     */
    private static void addMachine(JsonObject root, Machine machine, boolean scene) {
        if (machine == null) {
            return;
        }
        JsonObject json = new JsonObject();
        if (machine.phase() != null) {
            json.addProperty("phase", machine.phase());
        }
        if (scene) {
            json.addProperty("shutdown", machine.shutdown());
        } else {
            JsonObject progress = new JsonObject();
            progress.addProperty("now", machine.progressNow());
            progress.addProperty("total", machine.progressTotal());
            json.add("progress", progress);
        }
        if (machine.check() != null) {
            json.addProperty("check", machine.check());
        }
        if (scene) {
            if (machine.circuit() != null) {
                json.addProperty("circuit", machine.circuit());
            }
            if (!machine.circuits()
                .isEmpty()) {
                JsonArray array = new JsonArray();
                for (Circuit circuit : machine.circuits()) {
                    JsonObject item = new JsonObject();
                    item.addProperty("hatch", circuit.hatch());
                    if (circuit.circuit() != null) {
                        item.addProperty("circuit", circuit.circuit());
                    }
                    array.add(item);
                }
                json.add("circuits", array);
            }
        }
        root.add("machine", json);
    }
}

package io.github.gtnhshell.kernel.probe.json;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

import com.google.gson.JsonArray;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import io.github.gtnhshell.kernel.identity.MachineJson;
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot;
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.BlockInfo;
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.Config;
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.Content;
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.Energy;
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.Hatch;
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.HatchCoverage;
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.SharedMachine;
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.SlotGroup;
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.Slots;
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.State;
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.Summary;
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.Target;
import io.github.gtnhshell.kernel.probe.snapshot.ProbeDepth;
import io.github.gtnhshell.kernel.quantity.Quantity;

/**
 * 把快照投影成 JSON。
 *
 * <p>
 * 这是纯函数：只吃快照，不碰世界，因此可以脱离游戏单测。字段名与取舍规则全部集中在这里，
 * 换档位只是少输出几段，不需要另一套采集。
 *
 * <p>
 * 约定：读不到写成 "unknown"，确实没有写 null，不适用就不出现。
 */
public final class SnapshotJson {

    private SnapshotJson() {}

    /**
     * 投影一份快照。
     *
     * @param snapshot 快照
     * @param depth    详细程度
     * @return JSON 文本
     */
    public static String of(BlockSnapshot snapshot, ProbeDepth depth) {
        return objectOf(snapshot, depth).toString();
    }

    /**
     * 把快照投影成 JSON 对象，供需要继续追加字段的调用方使用。
     *
     * @param snapshot 快照
     * @param depth    详细程度
     * @return JSON 对象
     */
    public static JsonObject objectOf(BlockSnapshot snapshot, ProbeDepth depth) {
        JsonObject root = new JsonObject();
        root.add("target", target(snapshot.target()));
        root.add("block", block(snapshot.block()));
        root.addProperty(
            "coverage",
            snapshot.coverage()
                .jsonName());
        if (snapshot.tier() != null && !"none".equals(snapshot.tier())) {
            root.addProperty("tier", snapshot.tier());
        }
        root.add("hatchCoverage", hatchCoverage(snapshot.hatchCoverage()));
        if (depth == ProbeDepth.SUMMARY) {
            if (snapshot.state() != null) {
                root.addProperty(
                    "phase",
                    text(
                        snapshot.state()
                            .phase()));
            }
            root.add("summary", summaryOf(snapshot.contents()));
            return root;
        }
        addIdentity(root, snapshot);
        addSlots(root, snapshot.slots(), depth);
        if (!snapshot.contents()
            .isEmpty()) {
            root.add("contents", contents(snapshot.contents()));
        }
        JsonArray emptySlots = emptySlots(snapshot.slots(), snapshot.contents());
        if (emptySlots != null) {
            root.add("emptySlots", emptySlots);
        }
        addEnergy(root, snapshot);
        addConfig(root, snapshot.config());
        addState(root, snapshot.state());
        if (!snapshot.hatches()
            .isEmpty()) {
            root.add("hatches", hatches(snapshot.hatches(), depth));
        }
        if (snapshot.summary() != null) {
            root.add("summary", summary(snapshot.summary()));
        }
        return root;
    }

    /** 目标。 */
    private static JsonObject target(Target target) {
        JsonObject json = new JsonObject();
        if (target.id() != null && !target.id()
            .isEmpty()) {
            json.addProperty("id", target.id());
        }
        json.addProperty("name", text(target.name()));
        MachineJson.put(json, target.identity());
        if (!target.machine() && target.identity() != null
            && target.identity()
                .nameKey() != null
            && !target.identity()
                .nameKey()
                .isEmpty()) {
            json.addProperty(
                "nameKey",
                target.identity()
                    .nameKey());
        }
        json.addProperty("dim", target.dim());
        JsonArray pos = new JsonArray();
        pos.add(new JsonPrimitive(target.x()));
        pos.add(new JsonPrimitive(target.y()));
        pos.add(new JsonPrimitive(target.z()));
        json.add("pos", pos);
        return json;
    }

    /** 方块。 */
    private static JsonObject block(BlockInfo block) {
        JsonObject json = new JsonObject();
        json.addProperty("id", text(block.id()));
        json.addProperty("meta", block.meta());
        json.addProperty("te", text(block.teClass()));
        return json;
    }

    /** 机器身份与成型状态。 */
    private static void addIdentity(JsonObject root, BlockSnapshot snapshot) {
        if (snapshot.facing() != null) {
            root.addProperty("facing", snapshot.facing());
        }
        if (snapshot.owner() != null) {
            root.addProperty("owner", snapshot.owner());
        }
        if (snapshot.formed() != null) {
            root.addProperty("formed", snapshot.formed());
        }
        if (!snapshot.structureErrors()
            .isEmpty()) {
            JsonArray errors = new JsonArray();
            for (String error : snapshot.structureErrors()) {
                errors.add(new JsonPrimitive(error));
            }
            root.add("structureErrors", errors);
        }
    }

    /** 槽位结构。 */
    private static void addSlots(JsonObject root, Slots slots, ProbeDepth depth) {
        if (slots == null) {
            return;
        }
        JsonObject json = new JsonObject();
        if (slots.total() != null) {
            json.addProperty("total", slots.total());
        }
        if (slots.limit() != null) {
            json.addProperty("limit", slots.limit());
        }
        if (!slots.groups()
            .isEmpty()) {
            for (SlotGroup group : slots.groups()) {
                JsonObject groupJson = new JsonObject();
                JsonArray ids = new JsonArray();
                for (String id : group.ids()) {
                    ids.add(new JsonPrimitive(id));
                }
                groupJson.add("ids", ids);
                if (group.limit() != null) {
                    groupJson.addProperty("limit", group.limit());
                }
                if (group.capacity() != null) {
                    groupJson.addProperty("capacity", group.capacity());
                }
                json.add(group.role(), groupJson);
            }
        }
        if (!json.entrySet()
            .isEmpty()) {
            root.add("slots", json);
        }
    }

    /** 内容表。 */
    private static JsonObject contents(Map<String, Content> contents) {
        JsonObject json = new JsonObject();
        for (Map.Entry<String, Content> entry : contents.entrySet()) {
            json.add(entry.getKey(), content(entry.getValue()));
        }
        return json;
    }

    /**
     * 声明过但为空的槽位键。
     *
     * <p>
     * 只按 slots 的分组算：普通容器没有固定槽组，因此不给这个字段；没有任何空槽时也不写。
     * 这里只列键，不给空槽塞 null 条目，省字节。
     * </p>
     *
     * @param slots    槽位结构，可为 null
     * @param contents 内容表
     * @return 空槽键数组；没有槽组或没有空槽时为 null
     */
    private static JsonArray emptySlots(Slots slots, Map<String, Content> contents) {
        if (slots == null || slots.groups()
            .isEmpty()) {
            return null;
        }
        LinkedHashSet<String> empty = new LinkedHashSet<>();
        for (SlotGroup group : slots.groups()) {
            for (String id : group.ids()) {
                if (!contents.containsKey(id)) {
                    empty.add(id);
                }
            }
        }
        if (empty.isEmpty()) {
            return null;
        }
        JsonArray array = new JsonArray();
        for (String id : empty) {
            array.add(new JsonPrimitive(id));
        }
        return array;
    }

    /** 单个内容。 */
    private static JsonObject content(Content content) {
        JsonObject json = new JsonObject();
        if (content.itemId() != null) {
            json.addProperty("id", content.itemId());
            json.addProperty("name", text(content.itemName()));
            json.add("count", Quantity.json(content.count()));
        } else {
            json.addProperty("fluid", text(content.fluidId()));
            json.addProperty("name", text(content.fluidName()));
            json.add("amount", Quantity.json(content.amount()));
        }
        return json;
    }

    /** 能量。 */
    private static void addEnergy(JsonObject root, BlockSnapshot snapshot) {
        Energy energy = snapshot.energy();
        if (energy == null) {
            return;
        }
        JsonObject json = new JsonObject();
        put(json, "stored", energy.stored());
        put(json, "capacity", energy.capacity());
        put(json, "eut", energy.eut());
        put(json, "amperage", energy.amperage());
        if (!json.entrySet()
            .isEmpty()) {
            root.add("energy", json);
        }
    }

    /** 配置。 */
    private static void addConfig(JsonObject root, Config config) {
        if (config == null) {
            return;
        }
        JsonObject json = new JsonObject();
        if (config.circuit() != null) {
            json.addProperty("circuit", config.circuit());
        }
        if (config.mode() != null) {
            json.addProperty("mode", config.mode());
        }
        put(json, "batchMode", config.batchMode());
        if (config.voiding() != null) {
            json.addProperty("voiding", config.voiding());
        }
        put(json, "inputSeparation", config.inputSeparation());
        put(json, "lockRecipe", config.lockRecipe());
        if (!json.entrySet()
            .isEmpty()) {
            root.add("config", json);
        }
    }

    /** 运行状态。 */
    private static void addState(JsonObject root, State state) {
        if (state == null) {
            return;
        }
        JsonObject json = new JsonObject();
        json.addProperty("phase", text(state.phase()));
        JsonObject progress = new JsonObject();
        progress.addProperty("now", state.progressNow());
        progress.addProperty("total", state.progressTotal());
        json.add("progress", progress);
        if (!state.recipeIn()
            .isEmpty()
            || !state.recipeOut()
                .isEmpty()) {
            JsonArray in = new JsonArray();
            for (Content content : state.recipeIn()) {
                in.add(content(content));
            }
            JsonArray out = new JsonArray();
            for (Content content : state.recipeOut()) {
                out.add(content(content));
            }
            JsonObject recipe = new JsonObject();
            recipe.add("in", in);
            recipe.add("out", out);
            json.add("recipe", recipe);
        } else {
            json.add("recipe", JsonNull.INSTANCE);
        }
        put(json, "parallel", state.parallel());
        if (state.check() != null) {
            json.addProperty("check", state.check());
        }
        json.addProperty("shutdown", state.shutdown());
        put(json, "efficiency", state.efficiency());
        put(json, "pollution", state.pollution());
        if (!state.maintenance()
            .isEmpty()) {
            JsonObject maintenance = new JsonObject();
            JsonArray missing = new JsonArray();
            for (String tool : state.maintenance()) {
                missing.add(new JsonPrimitive(tool));
            }
            maintenance.add("missing", missing);
            json.add("maintenance", maintenance);
        }
        root.add("state", json);
    }

    /** 仓列表。 */
    private static JsonArray hatches(List<Hatch> hatches, ProbeDepth depth) {
        JsonArray array = new JsonArray();
        int index = 0;
        for (Hatch hatch : hatches) {
            JsonObject json = new JsonObject();
            // id 用来指代（由坐标派生，稳定）；index 只表示本次遍历里的第几个，不当地址用。
            json.addProperty("index", index++);
            json.addProperty("id", text(hatch.id()));
            JsonArray pos = new JsonArray();
            pos.add(new JsonPrimitive(hatch.x()));
            pos.add(new JsonPrimitive(hatch.y()));
            pos.add(new JsonPrimitive(hatch.z()));
            json.add("pos", pos);
            json.addProperty("kind", text(hatch.kind()));
            json.addProperty("name", text(hatch.name()));
            json.addProperty("color", text(hatch.color()));
            if (hatch.colorId() != null) {
                json.addProperty("colorId", hatch.colorId());
            } else {
                json.add("colorId", JsonNull.INSTANCE);
            }
            JsonArray sharedWith = new JsonArray();
            for (SharedMachine machine : hatch.sharedWith()) {
                JsonObject entry = new JsonObject();
                entry.addProperty("id", text(machine.id()));
                entry.addProperty("name", text(machine.name()));
                entry.addProperty("hatch", text(machine.hatch()));
                sharedWith.add(entry);
            }
            json.add("sharedWith", sharedWith);
            if (hatch.slots() != null && !hatch.slots()
                .groups()
                .isEmpty()) {
                JsonObject slots = new JsonObject();
                for (SlotGroup group : hatch.slots()
                    .groups()) {
                    JsonObject groupJson = new JsonObject();
                    JsonArray ids = new JsonArray();
                    for (String id : group.ids()) {
                        ids.add(new JsonPrimitive(id));
                    }
                    groupJson.add("ids", ids);
                    if (group.limit() != null) {
                        groupJson.addProperty("limit", group.limit());
                    }
                    if (group.capacity() != null) {
                        groupJson.addProperty("capacity", group.capacity());
                    }
                    slots.add(group.role(), groupJson);
                }
                json.add("slots", slots);
            }
            if (!hatch.contents()
                .isEmpty()) {
                json.add("contents", contents(hatch.contents()));
            }
            JsonArray emptySlots = emptySlots(hatch.slots(), hatch.contents());
            if (emptySlots != null) {
                json.add("emptySlots", emptySlots);
            }
            if (hatch.voltage() != null) {
                json.addProperty("voltage", hatch.voltage());
            }
            if (hatch.autoPull() != null) {
                JsonObject me = new JsonObject();
                me.addProperty("autoPull", hatch.autoPull());
                json.add("me", me);
            }
            array.add(json);
        }
        return array;
    }

    /** 共用仓扫描的覆盖统计。 */
    private static JsonObject hatchCoverage(HatchCoverage coverage) {
        HatchCoverage value = coverage == null ? HatchCoverage.NONE : coverage;
        JsonObject json = new JsonObject();
        json.addProperty("hatches", value.hatches());
        json.addProperty("shared", value.shared());
        json.addProperty("checkedBindings", value.checkedBindings());
        JsonArray incompleteIds = new JsonArray();
        for (String id : value.incompleteIds()) {
            incompleteIds.add(new JsonPrimitive(id));
        }
        json.add("incompleteIds", incompleteIds);
        return json;
    }

    /** 容器统计。 */
    private static JsonObject summary(Summary summary) {
        JsonObject json = new JsonObject();
        json.addProperty("kinds", summary.kinds());
        json.add("total", Quantity.json(summary.total()));
        return json;
    }

    /** 从内容表算统计，给极简档用。 */
    private static JsonObject summaryOf(Map<String, Content> contents) {
        int kinds = 0;
        int total = 0;
        for (Content content : contents.values()) {
            if (content.count() != null) {
                kinds++;
                total += content.count();
            }
        }
        JsonObject json = new JsonObject();
        json.addProperty("kinds", kinds);
        json.add("total", Quantity.json(total));
        return json;
    }

    /** 加数字，null 不写。 */
    private static void put(JsonObject json, String name, Number value) {
        if (value != null) {
            json.addProperty(name, value);
        }
    }

    /** 加布尔，null 不写。 */
    private static void put(JsonObject json, String name, Boolean value) {
        if (value != null) {
            json.addProperty(name, value);
        }
    }

    /** 文本兜底。 */
    private static String text(String value) {
        return value == null || value.isEmpty() ? "unknown" : value;
    }
}

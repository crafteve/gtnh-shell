package io.github.gtnhshell.kernel.probe.json;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot;
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.BlockInfo;
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.Config;
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.Content;
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.Hatch;
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.SlotGroup;
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.Slots;
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.Target;
import io.github.gtnhshell.kernel.probe.snapshot.Coverage;
import io.github.gtnhshell.kernel.probe.snapshot.ProbeDepth;

/** 探针投影：config 三态与 emptySlots 的纯数据单测。 */
class SnapshotJsonTest {

    @Test
    void configCircuitKeepsThreeStates() {
        JsonObject absent = json(snapshot(new Config(null, null, null, null, null, null), null, Map.of(), List.of()));
        assertFalse(absent.has("config"));

        JsonObject empty = json(snapshot(new Config(0, null, null, null, null, null), null, Map.of(), List.of()));
        assertEquals(
            0,
            empty.getAsJsonObject("config")
                .get("circuit")
                .getAsInt());

        JsonObject configured = json(snapshot(new Config(7, null, null, null, null, null), null, Map.of(), List.of()));
        assertEquals(
            7,
            configured.getAsJsonObject("config")
                .get("circuit")
                .getAsInt());
    }

    @Test
    void emptySlotsListDeclaredButEmptyKeys() {
        Slots slots = new Slots(
            List.of(
                new SlotGroup("input", List.of("5", "6"), 64, null),
                new SlotGroup("output", List.of("7"), 64, null)),
            null,
            null);
        JsonObject withEmpty = json(snapshot(null, slots, Map.of("5", Content.item("item:test:a", "甲", 1)), List.of()));
        assertEquals(
            "[\"6\",\"7\"]",
            withEmpty.getAsJsonArray("emptySlots")
                .toString());

        JsonObject allFilled = json(
            snapshot(
                null,
                slots,
                Map.of(
                    "5",
                    Content.item("item:test:a", "甲", 1),
                    "6",
                    Content.item("item:test:b", "乙", 1),
                    "7",
                    Content.item("item:test:c", "丙", 1)),
                List.of()));
        assertFalse(allFilled.has("emptySlots"));

        Slots container = new Slots(List.of(), 27, 64);
        JsonObject noGroups = json(snapshot(null, container, Map.of(), List.of()));
        assertFalse(noGroups.has("emptySlots"));
    }

    @Test
    void hatchAlsoListsEmptySlots() {
        Slots hatchSlots = new Slots(List.of(new SlotGroup("input", List.of("0", "1"), 64, null)), null, null);
        Hatch hatch = new Hatch(
            "h-1",
            0,
            0,
            0,
            "input_bus",
            "输入总线",
            hatchSlots,
            Map.of("0", Content.item("item:test:a", "甲", 1)),
            null,
            List.of(),
            null);
        JsonObject json = json(snapshot(null, null, Map.of(), List.of(hatch)));
        JsonArray empty = json.getAsJsonArray("hatches")
            .get(0)
            .getAsJsonObject()
            .getAsJsonArray("emptySlots");
        assertEquals("[\"1\"]", empty.toString());
        assertFalse(json.has("emptySlots"));
    }

    private static BlockSnapshot snapshot(Config config, Slots slots, Map<String, Content> contents,
        List<Hatch> hatches) {
        return new BlockSnapshot(
            new Target("b-1", "测试机器", null, 0, 1, 2, 3),
            new BlockInfo("test:machine", 0, "TestTile"),
            Coverage.GT_SINGLE,
            "LV",
            null,
            null,
            null,
            List.of(),
            slots,
            contents,
            null,
            config,
            null,
            hatches,
            null);
    }

    private static JsonObject json(BlockSnapshot snapshot) {
        return new JsonParser().parse(SnapshotJson.of(snapshot, ProbeDepth.STANDARD))
            .getAsJsonObject();
    }
}

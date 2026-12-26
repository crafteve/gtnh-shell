package io.github.gtnhshell.kernel.probe.json;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import io.github.gtnhshell.kernel.identity.BlockIdentity;
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot;
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.BlockInfo;
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.Config;
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.Content;
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.Hatch;
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.HatchCoverage;
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.SharedMachine;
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
            "uncolored",
            -1,
            List.of(),
            hatchSlots,
            Map.of("0", Content.item("item:test:a", "甲", 1)),
            null,
            null);
        JsonObject json = json(snapshot(null, null, Map.of(), List.of(hatch)));
        JsonArray empty = json.getAsJsonArray("hatches")
            .get(0)
            .getAsJsonObject()
            .getAsJsonArray("emptySlots");
        assertEquals("[\"1\"]", empty.toString());
        assertFalse(json.has("emptySlots"));
    }

    @Test
    void hatchProjectsColorAndSharedMachines() {
        Hatch hatch = new Hatch(
            "h-1234",
            1,
            2,
            3,
            "input_bus",
            "红色输入总线",
            "red",
            1,
            List.of(new SharedMachine("b-2", "多方块-卷板机-1-HV", "h-abcdef01")),
            null,
            Map.of(),
            null,
            null);
        JsonObject item = hatches(json(snapshot(null, null, Map.of(), List.of(hatch)))).get(0)
            .getAsJsonObject();
        assertEquals(
            "red",
            item.get("color")
                .getAsString());
        assertEquals(
            1,
            item.get("colorId")
                .getAsInt());
        JsonObject shared = item.getAsJsonArray("sharedWith")
            .get(0)
            .getAsJsonObject();
        assertEquals(
            "b-2",
            shared.get("id")
                .getAsString());
        assertEquals(
            "多方块-卷板机-1-HV",
            shared.get("name")
                .getAsString());
        assertEquals(
            "h-abcdef01",
            shared.get("hatch")
                .getAsString());
    }

    @Test
    void unreadableColorIsNullNotUncolored() {
        Hatch hatch = new Hatch(
            "h-1",
            0,
            0,
            0,
            "input_bus",
            "输入总线",
            "unknown",
            null,
            List.of(),
            null,
            Map.of(),
            null,
            null);
        JsonObject item = hatches(json(snapshot(null, null, Map.of(), List.of(hatch)))).get(0)
            .getAsJsonObject();
        assertEquals(
            "unknown",
            item.get("color")
                .getAsString());
        assertTrue(
            item.get("colorId")
                .isJsonNull());
        assertEquals(
            0,
            item.getAsJsonArray("sharedWith")
                .size());
    }

    @Test
    void hatchCoverageIsPresentAtEveryDepth() {
        HatchCoverage coverage = new HatchCoverage(2, 1, 3, List.of("b-9"));
        BlockSnapshot snapshot = new BlockSnapshot(
            machineTarget("测试机器"),
            new BlockInfo("test:machine", 0, "TestTile"),
            Coverage.GT_MULTIBLOCK,
            "HV",
            null,
            null,
            true,
            List.of(),
            null,
            Map.of(),
            null,
            null,
            null,
            List.of(),
            null,
            coverage);
        for (ProbeDepth depth : ProbeDepth.values()) {
            JsonObject json = new JsonParser().parse(SnapshotJson.of(snapshot, depth))
                .getAsJsonObject();
            JsonObject actual = json.getAsJsonObject("hatchCoverage");
            assertEquals(
                2,
                actual.get("hatches")
                    .getAsInt());
            assertEquals(
                1,
                actual.get("shared")
                    .getAsInt());
            assertEquals(
                3,
                actual.get("checkedBindings")
                    .getAsInt());
            assertEquals(
                "[\"b-9\"]",
                actual.getAsJsonArray("incompleteIds")
                    .toString());
        }
    }

    @Test
    void targetProjectsMachineIdentityWithoutLegacyNameKey() {
        Target target = new Target(
            "b-1",
            "多方块-卷板机-1-EV",
            0,
            1,
            2,
            3,
            true,
            new BlockIdentity(
                "gregtech:gt.blockmachines",
                1,
                "te",
                "old.key",
                "Industrial Bending Machine",
                "EV",
                "卷板机",
                true,
                "0",
                "gt.recipe.metalbender",
                List.of("HV", "HV")));
        for (ProbeDepth depth : ProbeDepth.values()) {
            JsonObject json = new JsonParser().parse(SnapshotJson.of(snapshotWithTarget(target), depth))
                .getAsJsonObject();
            JsonObject actual = json.getAsJsonObject("target");
            assertEquals(
                "多方块-卷板机-1-EV",
                actual.get("name")
                    .getAsString());
            assertEquals(
                "Industrial Bending Machine",
                actual.get("displayName")
                    .getAsString());
            assertEquals(
                "卷板机",
                actual.get("machineType")
                    .getAsString());
            assertTrue(
                actual.get("multiblock")
                    .getAsBoolean());
            assertEquals(
                "0",
                actual.get("mode")
                    .getAsString());
            assertEquals(
                "gt.recipe.metalbender",
                actual.get("recipeMap")
                    .getAsString());
            assertEquals(
                "EV",
                actual.get("tier")
                    .getAsString());
            assertEquals(
                "[\"HV\",\"HV\"]",
                actual.getAsJsonArray("energyHatchTiers")
                    .toString());
            assertFalse(actual.has("nameKey"));
        }
    }

    @Test
    void targetKeepsLegacyNameKeyForContainerLocalization() {
        Target target = new Target(
            "b-2",
            "箱子-1",
            0,
            4,
            5,
            6,
            false,
            new BlockIdentity("minecraft:chest", 0, "TileEntityChest", "tile.chest.name", "Chest", "none"));
        JsonObject actual = json(snapshotWithTarget(target)).getAsJsonObject("target");
        assertEquals(
            "箱子-1",
            actual.get("name")
                .getAsString());
        assertEquals(
            "tile.chest.name",
            actual.get("nameKey")
                .getAsString());
        assertEquals(
            "Chest",
            actual.get("machineType")
                .getAsString());
        assertEquals(
            "none",
            actual.get("tier")
                .getAsString());
        assertFalse(
            actual.get("multiblock")
                .getAsBoolean());
        assertTrue(
            actual.get("mode")
                .isJsonNull());
        assertTrue(
            actual.get("recipeMap")
                .isJsonNull());
        assertEquals(
            "[]",
            actual.getAsJsonArray("energyHatchTiers")
                .toString());
    }

    @Test
    void hatchCoverageCountsOnlySharedHatches() {
        Hatch shared = new Hatch(
            "h-1",
            0,
            0,
            0,
            "input_bus",
            "输入总线 A",
            "uncolored",
            -1,
            List.of(new SharedMachine("b-2", "另一台", "h-1")),
            null,
            Map.of(),
            null,
            null);
        Hatch plain = new Hatch(
            "h-2",
            0,
            0,
            1,
            "input_bus",
            "输入总线 B",
            "uncolored",
            -1,
            List.of(),
            null,
            Map.of(),
            null,
            null);
        HatchCoverage coverage = HatchCoverage.of(List.of(shared, plain), 2, List.of("b-x"));
        assertEquals(2, coverage.hatches());
        assertEquals(1, coverage.shared());
        assertEquals(2, coverage.checkedBindings());
        assertEquals(List.of("b-x"), coverage.incompleteIds());
    }

    private static BlockSnapshot snapshot(Config config, Slots slots, Map<String, Content> contents,
        List<Hatch> hatches) {
        return new BlockSnapshot(
            machineTarget("测试机器"),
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
            null,
            HatchCoverage.NONE);
    }

    private static BlockSnapshot snapshotWithTarget(Target target) {
        return new BlockSnapshot(
            target,
            new BlockInfo("test:machine", 0, "TestTile"),
            Coverage.GT_SINGLE,
            "LV",
            null,
            null,
            null,
            List.of(),
            null,
            Map.of(),
            null,
            null,
            null,
            List.of(),
            null,
            HatchCoverage.NONE);
    }

    private static Target machineTarget(String name) {
        return new Target(
            "b-1",
            name,
            0,
            1,
            2,
            3,
            true,
            new BlockIdentity(
                "gregtech:gt.blockmachines",
                1,
                "te",
                "old.key",
                "Industrial Bending Machine",
                "LV",
                "卷板机",
                false,
                null,
                "gt.recipe.metalbender",
                List.of()));
    }

    private static JsonObject json(BlockSnapshot snapshot) {
        return new JsonParser().parse(SnapshotJson.of(snapshot, ProbeDepth.STANDARD))
            .getAsJsonObject();
    }

    private static JsonArray hatches(JsonObject json) {
        return json.getAsJsonArray("hatches");
    }
}

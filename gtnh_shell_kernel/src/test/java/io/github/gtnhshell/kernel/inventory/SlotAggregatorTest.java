package io.github.gtnhshell.kernel.inventory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.Content;

/** 槽位聚合：合并、逐槽、按 NBT 拆组。 */
class SlotAggregatorTest {

    private static Map<String, Content> contents() {
        Map<String, Content> map = new LinkedHashMap<>();
        map.put("4", Content.item("item:minecraft:iron_ingot:0", "铁锭", 64));
        map.put("5", Content.item("item:minecraft:iron_ingot:0", "铁锭", 36));
        map.put("6", Content.item("item:minecraft:gold_ingot:0", "金锭", 8));
        return map;
    }

    @Test
    void mergesSameItem() {
        List<InventoryEntry> entries = SlotAggregator.fold(contents(), true, false, "");

        assertEquals(2, entries.size());
        assertEquals(
            "item:minecraft:iron_ingot:0",
            entries.get(0)
                .id());
        assertEquals(
            100,
            entries.get(0)
                .amount());
        assertTrue(
            entries.get(0)
                .parts()
                .isEmpty());
    }

    @Test
    void keepsSlotsWhenNotMerging() {
        List<InventoryEntry> entries = SlotAggregator.fold(contents(), false, false, "");

        InventoryEntry iron = entries.get(0);
        assertEquals(
            2,
            iron.parts()
                .size());
        assertEquals(
            "4",
            iron.parts()
                .get(0)
                .key());
        assertEquals(
            64,
            iron.parts()
                .get(0)
                .amount());
        assertEquals(
            "5",
            iron.parts()
                .get(1)
                .key());
        assertEquals(
            36,
            iron.parts()
                .get(1)
                .amount());
    }

    @Test
    void splitsByNbtWhenEnabled() {
        Map<String, Content> map = new LinkedHashMap<>();
        map.put("0", Content.item("item:x:0", "X", 2, "aaaa1111"));
        map.put("1", Content.item("item:x:0", "X", 1, "bbbb2222"));
        map.put("2", Content.item("item:x:0", "X", 4, null));

        List<InventoryEntry> entries = SlotAggregator.fold(map, true, true, "");

        assertEquals(3, entries.size());
    }

    @Test
    void mergesAcrossNbtWhenDisabled() {
        Map<String, Content> map = new LinkedHashMap<>();
        map.put("0", Content.item("item:x:0", "X", 2, "aaaa1111"));
        map.put("1", Content.item("item:x:0", "X", 1, "bbbb2222"));

        List<InventoryEntry> entries = SlotAggregator.fold(map, true, false, "");

        assertEquals(1, entries.size());
        assertEquals(
            3,
            entries.get(0)
                .amount());
        assertEquals(
            null,
            entries.get(0)
                .nbt());
    }

    @Test
    void appliesSlotPrefix() {
        List<InventoryEntry> entries = SlotAggregator.fold(contents(), false, false, "in-");

        assertEquals(
            "in-4",
            entries.get(0)
                .parts()
                .get(0)
                .key());
    }

    @Test
    void aggregatesFluids() {
        Map<String, Content> map = new LinkedHashMap<>();
        map.put("t0", Content.fluid("fluid:water", "水", 1000));
        map.put("t1", Content.fluid("fluid:water", "水", 500));

        List<InventoryEntry> entries = SlotAggregator.fold(map, true, false, "");

        assertEquals(1, entries.size());
        assertEquals(
            1500,
            entries.get(0)
                .amount());
    }

    @Test
    void skipsEmptyAndZero() {
        Map<String, Content> map = new LinkedHashMap<>();
        map.put("0", Content.item("item:x:0", "X", 0));

        assertTrue(
            SlotAggregator.fold(map, true, false, "")
                .isEmpty());
    }
}

package io.github.gtnhshell.kernel.transfer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.Content;

/**
 * 清场纯逻辑：限额、变多检测、聚合、扣减、分配。
 */
class CleanPlannerTest {

    /** 物品内容。 */
    private static Content item(String id, int count) {
        return Content.item(id, id, count);
    }

    /** 流体内容。 */
    private static Content fluid(String id, int amount) {
        return Content.fluid(id, id, amount);
    }

    @Test
    void precheckRejectsTooManyKinds() {
        Map<String, Content> contents = new LinkedHashMap<>();
        for (int index = 0; index < 201; index++) {
            contentPut(contents, item("item:a:" + index, 1));
        }
        assertEquals("too_many_kinds", CleanPlanner.precheck(contents, CleanLimits.of(200, 10000L, 10000L, 20)));
        assertNull(CleanPlanner.precheck(contents, CleanLimits.of(300, 10000L, 10000L, 20)));
    }

    @Test
    void precheckRejectsOversizedItemAndFluid() {
        Map<String, Content> contents = new LinkedHashMap<>();
        contentPut(contents, item("item:a:0", 10001));
        assertEquals("too_much_item", CleanPlanner.precheck(contents, CleanLimits.of(200, 10000L, 10000L, 20)));

        Map<String, Content> fluids = new LinkedHashMap<>();
        contentPut(fluids, fluid("fluid:water", 10001));
        assertEquals("too_much_fluid", CleanPlanner.precheck(fluids, CleanLimits.of(200, 10000L, 10000L, 20)));
    }

    @Test
    void precheckPassesWithinLimits() {
        Map<String, Content> contents = new LinkedHashMap<>();
        contentPut(contents, item("item:a:0", 10000));
        contentPut(contents, fluid("fluid:water", 10000));
        assertNull(CleanPlanner.precheck(contents, CleanLimits.of(200, 10000L, 10000L, 20)));
    }

    @Test
    void increasedIgnoresFirstSnapshotAndDetectsGrowth() {
        Map<String, Content> current = new LinkedHashMap<>();
        contentPut(current, item("item:a:0", 10));
        assertNull(CleanPlanner.increased(current, Map.of()));

        Map<String, Long> expected = Map.of(CleanPlanner.keyOf(item("item:a:0", 10)), 10L);
        assertNull(CleanPlanner.increased(current, expected));
        assertNull(CleanPlanner.increased(Map.of(), expected));
    }

    @Test
    void increasedRejectsNewOrBiggerContent() {
        Map<String, Long> expected = Map.of(CleanPlanner.keyOf(item("item:a:0", 10)), 10L);
        Map<String, Content> bigger = new LinkedHashMap<>();
        contentPut(bigger, item("item:a:0", 11));
        assertEquals("source_increased", CleanPlanner.increased(bigger, expected));

        Map<String, Content> fresh = new LinkedHashMap<>();
        contentPut(fresh, item("item:b:0", 1));
        assertEquals("source_increased", CleanPlanner.increased(fresh, expected));
    }

    @Test
    void aggregateMergesSameIdAndSplitsByNbt() {
        List<Content> flat = List.of(
            Content.item("item:a:0", "a", 3),
            Content.item("item:a:0", "a", 2),
            Content.item("item:a:0", "a", 1, "token"));
        Map<String, Content> result = CleanPlanner.aggregate(flat);
        assertEquals(2, result.size());
        assertEquals(5, CleanPlanner.amountOf(result.get(CleanPlanner.keyOf(Content.item("item:a:0", "a", 1)))));
    }

    @Test
    void subtractRemovesEmptyKey() {
        Map<String, Content> contents = new LinkedHashMap<>();
        Content value = item("item:a:0", 5);
        contentPut(contents, value);
        String key = CleanPlanner.keyOf(value);
        CleanPlanner.subtract(contents, key, 2);
        assertEquals(3, CleanPlanner.amountOf(contents.get(key)));
        CleanPlanner.subtract(contents, key, 3);
        assertTrue(contents.isEmpty());
    }

    @Test
    void allocatePicksFirstTargetWithRoom() {
        List<CleanPlanner.TargetCapacity> capacities = List
            .of(new CleanPlanner.TargetCapacity("ae", 0), new CleanPlanner.TargetCapacity("box", 10));
        CleanPlanner.Allocation allocation = CleanPlanner.allocate(8, capacities);
        assertNotNull(allocation);
        assertEquals("box", allocation.targetId());
        assertEquals(8, allocation.amount());

        CleanPlanner.Allocation capped = CleanPlanner.allocate(20, capacities);
        assertEquals(10, capped.amount());
    }

    @Test
    void allocateFailsWhenNothingFits() {
        assertNull(CleanPlanner.allocate(1, List.of(new CleanPlanner.TargetCapacity("ae", 0))));
    }

    @Test
    void limitsNormalizeUnknownValues() {
        CleanLimits limits = CleanLimits.of(0, 0L, 0L, -1);
        assertEquals(CleanLimits.DEFAULT_KINDS_LIMIT, limits.kindsLimit());
        assertEquals(CleanLimits.DEFAULT_MAX_ITEM, limits.maxItem());
        assertEquals(CleanLimits.DEFAULT_MAX_FLUID, limits.maxFluid());
        assertEquals(CleanLimits.DEFAULT_STEPS_LIMIT, limits.stepsLimit());
        assertEquals(
            CleanLimits.MAX_STEPS_LIMIT,
            CleanLimits.of(1, 1L, 1L, 100000)
                .stepsLimit());
    }

    /** 按键放内容。 */
    private static void contentPut(Map<String, Content> contents, Content content) {
        contents.put(CleanPlanner.keyOf(content), content);
    }
}

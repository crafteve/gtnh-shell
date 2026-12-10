package io.github.gtnhshell.kernel.transfer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.Content;

/**
 * 账本：按 id 汇总、名单外单独记账、命中与未命中计数、名单与通道兼容。
 */
class CollectTallyTest {

    @Test
    void aggregatesSameIdAcrossSlots() {
        CollectTally tally = new CollectTally(List.of());
        tally.add(item("item:a:0", 64), 64);
        tally.add(item("item:a:0", 8), 8);
        assertEquals(
            1,
            tally.collected()
                .size());
        assertEquals(
            72L,
            tally.collected()
                .get(0)
                .count());
        assertEquals(0, tally.expectHit());
        assertEquals(0, tally.expectMiss());
    }

    @Test
    void keepsItemAndFluidApart() {
        CollectTally tally = new CollectTally(List.of());
        tally.add(item("item:a:0", 1), 1);
        tally.add(fluid("fluid:steam", 100), 100);
        assertEquals(
            2,
            tally.collected()
                .size());
        assertEquals(
            "item",
            tally.collected()
                .get(0)
                .kind());
        assertEquals(
            "fluid",
            tally.collected()
                .get(1)
                .kind());
    }

    @Test
    void unlistedOutputGoesToUnexpectedOnly() {
        CollectTally tally = new CollectTally(List.of("item:a:0"));
        tally.add(item("item:b:0", 3), 3);
        assertTrue(
            tally.collected()
                .isEmpty());
        assertEquals(
            1,
            tally.unexpected()
                .size());
        assertEquals(0, tally.expectHit());
        assertEquals(1, tally.expectMiss());
    }

    @Test
    void listedOutputCountsAsHit() {
        CollectTally tally = new CollectTally(List.of("item:a:0"));
        tally.add(item("item:a:0", 64), 64);
        assertEquals(1, tally.expectHit());
        assertEquals(0, tally.expectMiss());
        assertEquals(
            "item:a:0",
            tally.collected()
                .get(0)
                .id());
    }

    @Test
    void expectMatchesByIdWhateverTheNbt() {
        CollectTally tally = new CollectTally(List.of("item:a:0"));
        tally.add(Content.item("item:a:0", "有 NBT 的那种", 1, "nbt:deadbeef"), 1);
        assertEquals(1, tally.expectHit());
        assertEquals(
            1,
            tally.collected()
                .size());
    }

    @Test
    void zeroOrNegativeAmountIsNotCounted() {
        CollectTally tally = new CollectTally(List.of());
        tally.add(item("item:a:0", 0), 0);
        assertTrue(
            tally.collected()
                .isEmpty());
    }

    @Test
    void compatibleRejectsListWithoutChannel() {
        assertTrue(CollectTally.compatible(List.of("item:a:0"), true, true));
        assertTrue(CollectTally.compatible(List.of("fluid:a"), true, true));
        assertFalse(CollectTally.compatible(List.of("item:a:0"), false, true));
        assertFalse(CollectTally.compatible(List.of("fluid:a"), true, false));
        assertFalse(CollectTally.compatible(List.of("a"), true, true));
        assertFalse(CollectTally.compatible(List.of(""), true, true));
    }

    @Test
    void rowsOfAggregatesInputsByIdWithoutTouchingExpect() {
        CollectTally tally = new CollectTally(List.of("item:a:0"));
        List<CollectTally.Row> rows = CollectTally
            .rowsOf(List.of(item("item:a:0", 4), item("item:a:0", 6), fluid("fluid:steam", 500)));
        assertEquals(2, rows.size());
        assertEquals(
            10L,
            rows.get(0)
                .count());
        assertEquals(
            "fluid",
            rows.get(1)
                .kind());
        assertEquals(
            500L,
            rows.get(1)
                .count());
        // 输入快照不参与 expect 计数。
        assertEquals(0, tally.expectHit());
        assertEquals(0, tally.expectMiss());
    }

    @Test
    void rowsOfSkipsNullAndEmptyContent() {
        assertEquals(
            0,
            CollectTally.rowsOf(null)
                .size());
        assertEquals(
            0,
            CollectTally.rowsOf(java.util.Arrays.asList(null, item("item:a:0", 0)))
                .size());
    }

    private static Content item(String id, int count) {
        return Content.item(id, id, count);
    }

    private static Content fluid(String id, int amount) {
        return Content.fluid(id, id, amount);
    }
}

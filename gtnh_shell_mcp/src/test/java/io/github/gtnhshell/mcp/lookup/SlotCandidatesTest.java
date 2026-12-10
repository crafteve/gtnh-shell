package io.github.gtnhshell.mcp.lookup;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;

/** SlotCandidates 的纯逻辑测试：按 id:meta 归并候选、保留首次出现的顺序。 */
class SlotCandidatesTest {

    @Test
    void mergesSameKeyKeepingFirstOccurrence() {
        List<Integer> indexes = SlotCandidates
            .firstOccurrences(Arrays.asList("minecraft:fish:0", "minecraft:fish:1", "minecraft:fish:0"));
        assertEquals(Arrays.asList(0, 1), indexes);
    }

    @Test
    void keepsOrderOfDistinctCandidates() {
        List<Integer> indexes = SlotCandidates.firstOccurrences(Arrays.asList("a:1", "b:2", "c:3", "b:2", "a:1"));
        assertEquals(Arrays.asList(0, 1, 2), indexes);
    }

    @Test
    void allSameKeyCollapsesToOne() {
        List<Integer> indexes = SlotCandidates.firstOccurrences(Arrays.asList("x:0", "x:0", "x:0", "x:0"));
        assertEquals(Collections.singletonList(0), indexes);
    }

    @Test
    void emptyInputYieldsEmptyResult() {
        assertTrue(
            SlotCandidates.firstOccurrences(Collections.emptyList())
                .isEmpty());
        assertTrue(
            SlotCandidates.firstOccurrences(null)
                .isEmpty());
    }
}

package io.github.gtnhshell.mcp.lookup;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

/** 不启动游戏，检查比较结果的完整性、预算和续查位置。 */
class RecipeLookupTest {

    @Test
    void exactOutputAfterTenAliasesIsReachableButSearchIsBounded() {
        Map<String, Object> other = Map.of("out", List.of(Map.of("any", List.of(Map.of("id", "ordinary")))));
        Map<String, Object> exact = Map.of("out", List.of(Map.of("any", List.of(Map.of("id", "smd")))));
        assertEquals(10, RecipeLookup.firstOutput("smd", 11, index -> index == 10 ? exact : other));
        assertEquals(-1, RecipeLookup.firstOutput("smd", 1000, index -> {
            assertTrue(index < 16);
            return other;
        }));
    }

    @Test
    void previewBudgetCoversDifferentTypesFirst() {
        int[] totals = { 40, 0, 1, 10 };
        assertArrayEquals(new int[] { 2, 0, 1, 1 }, RecipeLookup.previewCounts(totals, 4, 4));
        assertArrayEquals(new int[] { 0, 0, 0, 0 }, RecipeLookup.previewCounts(totals, 4, 0));
        assertArrayEquals(new int[] { 5, 0, 1, 5 }, RecipeLookup.previewCounts(totals, 20, 5));
    }

    @Test
    void previewNeverCutsOrSkipsAnOversizedRecipe() {
        Map<String, Object> small = Map.of("n", 1);
        Map<String, Object> large = Map.of("gt", Map.of("condition", "需要超净间"));
        Map<String, Object> group = new LinkedHashMap<>();
        int left = RecipeLookup.addPreviews(group, List.of(small, large, small), 3, 18);
        assertEquals(9, left);
        assertEquals(List.of(small), group.get("previews"));
        assertEquals(2, group.get("remaining"));
        assertTrue(
            group.get("previewLimit")
                .toString()
                .contains("offset=1"));
        Map<String, Object> next = new LinkedHashMap<>();
        RecipeLookup.addPreviews(next, List.of(large), 1, left);
        assertFalse(next.containsKey("previews"));
        assertEquals(1, next.get("remaining"));
    }

    @Test
    void comparisonPreservesAllFieldsAndSlots() {
        Map<String, Object> recipe = Map.of(
            "in",
            List.of(Map.of("any", List.of("a", "b"), "n", 2), Map.of("any", List.of("c"), "catalyst", true)),
            "out",
            List.of(Map.of("any", List.of("d"), "p", 50)),
            "gt",
            Map.of("condition", "需要低重力"));
        Map<String, Object> group = new LinkedHashMap<>();
        RecipeLookup.addPreviews(group, List.of(recipe), 1, 500);
        assertEquals(Map.of("previews", List.of(recipe)), group);
    }

    @Test
    void handlerFailureCannotBecomeAFreeRecipe() {
        List<Map<String, Object>> inputs = new ArrayList<>(List.of(Map.of("n", 2)));
        List<Map<String, Object>> outputs = new ArrayList<>(List.of(Map.of("n", 3)));
        Map<String, Object> recipe = new LinkedHashMap<>();
        recipe.put("in", inputs);
        recipe.put("out", outputs);
        RecipeCodec.discardPartial(recipe, inputs, "inputError", new IllegalStateException());
        assertTrue(inputs.isEmpty());
        assertEquals(List.of(Map.of("n", 3)), outputs);
        RecipeCodec.discardPartial(recipe, outputs, "outputError", new IllegalArgumentException());
        assertTrue(outputs.isEmpty());
        assertEquals(true, recipe.get("incomplete"));
        assertEquals("IllegalStateException", recipe.get("inputError"));
        assertEquals("IllegalArgumentException", recipe.get("outputError"));
        assertFalse(RecipeLookup.isGraphicSample(recipe));
    }

    @Test
    void failedReadsAreNotGraphicRecipes() {
        assertTrue(RecipeLookup.isGraphicSample(Map.of("in", List.of(), "out", List.of())));
        assertFalse(RecipeLookup.isGraphicSample(Map.of("incomplete", true, "in", List.of(), "out", List.of())));
    }

    @Test
    void onlyNonConsumedProgrammedCircuitsAreRoutingCircuits() {
        assertTrue(RecipeCodec.isRoutingCircuit("gregtech:gt.integrated_circuit", 0));
        assertFalse(RecipeCodec.isRoutingCircuit("gregtech:gt.integrated_circuit", 1));
        assertFalse(RecipeCodec.isRoutingCircuit("dreamcraft:CircuitEV", 1));
        assertFalse(RecipeCodec.isRoutingCircuit("GoodGenerator:huiCircuit", 0));
        assertFalse(RecipeCodec.isRoutingCircuit("minecraft:diamond", 0));
        assertFalse(RecipeCodec.isRoutingCircuit("gregtech:gt.metaitem.01", 0));
        assertFalse(RecipeCodec.isRoutingCircuit(null, 0));
    }

    @Test
    void groupPageThirtyOneIsReachable() {
        Map<String, Object> first = new LinkedHashMap<>();
        RecipeLookup.putPage(first, Paging.of(31, 0, 30), "groupsTruncated");
        assertEquals(Map.of("offset", 0, "nextOffset", 30, "groupsTruncated", true), first);
        Map<String, Object> last = new LinkedHashMap<>();
        RecipeLookup.putPage(last, Paging.of(31, (int) first.get("nextOffset"), 30), "groupsTruncated");
        assertEquals(Map.of("offset", 30, "groupsTruncated", false), last);
    }
}

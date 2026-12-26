package io.github.gtnhshell.mcp;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import io.github.gtnhshell.mcp.protocol.ToolDefinition;

/** 检查实际注册的工具说明与副作用标记，避免误导调用方。 */
class ToolCatalogTest {

    @Test
    void cancellationChangesJobState() {
        assertFalse(tool("job_cancel").isReadOnly());
        assertTrue(tool("job_status").isReadOnly());
    }

    @Test
    void onlyRecipesExplainSupplyFailure() {
        String recipes = tool("search_recipes").getDescription();
        String usages = tool("search_usages").getDescription();
        assertTrue(recipes.contains("任一必需槽的全部候选均不可行"));
        assertTrue(recipes.contains("断供"));
        assertFalse(usages.contains("断供"));
        assertFalse(usages.contains("不可行"));
        assertTrue(recipes.contains("等量成品"));
        assertTrue(recipes.contains("只查未知候选"));
        assertTrue(recipes.contains("targets"));
        for (String rule : new String[] { "nextOffset", "recipesTruncated", "anyTotal", "catalyst", "remaining",
            "machinesFrom", "condition", "incomplete" }) {
            assertTrue(recipes.contains(rule), rule);
            assertTrue(usages.contains(rule), rule);
        }
    }

    @Test
    void defaultComparisonIsBoundedAcrossTargets() {
        assertEquals(4, ToolCatalog.defaultSamples(1));
        for (int targets = 1; targets <= 16; targets++) {
            int perTarget = ToolCatalog.defaultSamples(targets);
            assertTrue(perTarget > 0);
            assertTrue(perTarget * targets <= 16);
        }
    }

    @Test
    void onlyIdenticalMachineListsShareAnOwner() {
        Map<String, Object> first = new LinkedHashMap<>(Map.of("target", "a", "machines", List.of("m")));
        Map<String, Object> same = new LinkedHashMap<>(Map.of("target", "b", "machines", List.of("m")));
        Map<String, Object> other = new LinkedHashMap<>(Map.of("target", "c", "machines", List.of("n")));
        ToolCatalog.shareMachines(List.of(Map.of("error", "bad_target"), first, same, other));
        assertEquals(List.of("m"), first.get("machines"));
        assertEquals("a", same.get("machinesFrom"));
        assertFalse(same.containsKey("machines"));
        assertEquals(List.of("n"), other.get("machines"));
    }

    private static ToolDefinition tool(String name) {
        return ToolCatalog.tools()
            .stream()
            .filter(tool -> name.equals(tool.getName()))
            .findFirst()
            .orElseThrow();
    }
}

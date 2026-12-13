package io.github.gtnhshell.mcp;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
        for (String rule : new String[] { "nextOffset", "recipesTruncated", "anyTotal", "catalyst" }) {
            assertTrue(recipes.contains(rule), rule);
            assertTrue(usages.contains(rule), rule);
        }
    }

    private static ToolDefinition tool(String name) {
        return ToolCatalog.tools()
            .stream()
            .filter(tool -> name.equals(tool.getName()))
            .findFirst()
            .orElseThrow();
    }
}

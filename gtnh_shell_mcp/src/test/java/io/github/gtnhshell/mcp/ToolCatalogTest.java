package io.github.gtnhshell.mcp;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import io.github.gtnhshell.mcp.protocol.ToolDefinition;
import io.github.gtnhshell.mcp.protocol.ToolExecutionException;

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

    @Test
    void moveColorOptionsAndValidationComeFromSharedCases() throws IOException, ToolExecutionException {
        JsonObject cases = machineCases();
        ToolDefinition move = tool("run_move");
        Map<String, Object> color = property(move, "toColor");
        assertEquals("string", color.get("type"));
        Set<String> expected = new LinkedHashSet<>();
        for (JsonElement element : cases.getAsJsonArray("colors")) {
            expected.add(element.getAsString());
        }
        assertEquals(expected, new LinkedHashSet<>(stringList(color.get("enum"))));
        assertNull(ToolCatalog.moveColorArgument(null));
        for (String name : expected) {
            assertEquals(name, ToolCatalog.moveColorArgument(name));
        }
        for (JsonElement element : cases.getAsJsonArray("invalidColors")) {
            assertColorRejected(element.getAsString());
        }
        assertColorRejected("");
        assertColorRejected(17);
        String description = move.getDescription();
        for (String rule : new String[] { "toColor", "uncolored", "多方块", "例外", "color_conflict", "hatchColors",
            "bad_argument", "bridge_mismatch", "不跨色", "run_clean", "run_collect", "toSlot", "toHatch" }) {
            assertTrue(description.contains(rule), rule);
        }
        String propertyText = String.valueOf(color.get("description"));
        for (String rule : new String[] { "省略", "未染色", "toSlot", "toHatch", "bad_argument" }) {
            assertTrue(propertyText.contains(rule), rule);
        }
    }

    @Test
    void probeDescriptionCoversMachineCasesFields() throws IOException {
        JsonObject cases = machineCases();
        String probe = tool("run_probe").getDescription();
        for (JsonElement field : cases.getAsJsonArray("probeFields")) {
            assertTrue(probe.contains(field.getAsString()), field.getAsString());
        }
        for (JsonElement field : cases.getAsJsonArray("hatchFields")) {
            assertTrue(probe.contains(field.getAsString()), field.getAsString());
        }
        for (String rule : new String[] { "hatchCoverage", "incompleteIds", "supported", "unsupported", "configured",
            "requirementMet", "cleannessPercent", "bypassed", "not_applicable", "run_set_circuit", "无需制作", "不会加载区块" }) {
            assertTrue(probe.contains(rule), rule);
        }
    }

    @Test
    void routingCircuitIsExplainedAsNonConsumedVirtualConfiguration() {
        for (String name : List.of("search_recipes", "search_usages")) {
            String text = tool(name).getDescription();
            for (String rule : new String[] { "routingCircuit", "run_set_circuit", "virtualCircuit", "无需合成", "真实消耗件",
                "catalyst", "数量大于 0" }) {
                assertTrue(text.contains(rule), name + ":" + rule);
            }
        }
        String setCircuit = tool("run_set_circuit").getDescription();
        for (String rule : new String[] { "virtualCircuit", "supported=true", "unsupported", "无需制作", "真实消耗",
            "routingCircuit" }) {
            assertTrue(setCircuit.contains(rule), rule);
        }
    }

    @Test
    void machineIdentityFieldsAreExplainedForProbeAndBindings() {
        for (String name : List.of("run_probe", "run_list_bindings")) {
            String text = tool(name).getDescription();
            for (String rule : new String[] { "name", "displayName", "machineType", "multiblock", "mode", "recipeMap",
                "tier", "energyHatchTiers", "unknown" }) {
                assertTrue(text.contains(rule), name + ":" + rule);
            }
        }
        String probe = tool("run_probe").getDescription();
        assertTrue(probe.contains("双 HV 大化反为 EV"));
        assertTrue(probe.contains("[HV,HV]"));
    }

    private static ToolDefinition tool(String name) {
        return ToolCatalog.tools()
            .stream()
            .filter(tool -> name.equals(tool.getName()))
            .findFirst()
            .orElseThrow();
    }

    private static JsonObject machineCases() throws IOException {
        return new JsonParser().parse(Files.readString(Path.of("../docs/spec/machine-cases.json")))
            .getAsJsonObject();
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> property(ToolDefinition tool, String name) {
        Map<String, Object> properties = (Map<String, Object>) tool.getInputSchema()
            .get("properties");
        return (Map<String, Object>) properties.get(name);
    }

    @SuppressWarnings("unchecked")
    private static List<String> stringList(Object value) {
        return (List<String>) value;
    }

    private static void assertColorRejected(Object raw) {
        ToolExecutionException error = assertThrows(
            ToolExecutionException.class,
            () -> ToolCatalog.moveColorArgument(raw));
        assertEquals("bad_argument", error.getCode());
    }
}

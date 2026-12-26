package io.github.gtnhshell.mcp.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/** 读取共享契约用例，检查桥接受的颜色名与内核完全一致。 */
class MoveColorsTest {

    @Test
    void matchesSharedColorCases() throws IOException {
        JsonObject cases = machineCases();
        for (JsonElement color : cases.getAsJsonArray("colors")) {
            assertTrue(MoveColors.valid(color.getAsString()), color.getAsString());
        }
        for (JsonElement color : cases.getAsJsonArray("invalidColors")) {
            assertFalse(MoveColors.valid(color.getAsString()), color.getAsString());
        }
        assertFalse(MoveColors.valid(null));
        assertFalse(MoveColors.valid(""));
        assertFalse(MoveColors.valid("Red"));
        assertFalse(MoveColors.valid(" red "));
    }

    @Test
    void exposesEverySharedColorExactlyOnce() throws IOException {
        JsonObject cases = machineCases();
        List<String> names = MoveColors.names();
        assertEquals(names.size(), new HashSet<>(names).size());
        Set<String> shared = new HashSet<>();
        for (JsonElement color : cases.getAsJsonArray("colors")) {
            shared.add(color.getAsString());
        }
        assertEquals(shared, new HashSet<>(names));
    }

    private static JsonObject machineCases() throws IOException {
        return new JsonParser().parse(Files.readString(Path.of("../docs/spec/machine-cases.json")))
            .getAsJsonObject();
    }
}

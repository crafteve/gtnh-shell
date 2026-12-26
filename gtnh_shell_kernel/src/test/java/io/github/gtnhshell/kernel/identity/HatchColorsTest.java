package io.github.gtnhshell.kernel.identity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/** 同一组契约用例约束客户端可选项和服务端选仓。 */
class HatchColorsTest {

    @Test
    void matchesSharedCases() throws IOException {
        JsonObject cases = new JsonParser().parse(Files.readString(Path.of("../docs/spec/machine-cases.json")))
            .getAsJsonObject();
        for (JsonElement color : cases.getAsJsonArray("colors")) {
            assertTrue(HatchColors.valid(color.getAsString()));
        }
        for (JsonElement color : cases.getAsJsonArray("invalidColors")) {
            assertFalse(HatchColors.valid(color.getAsString()));
        }
        for (JsonElement element : cases.getAsJsonArray("moves")) {
            JsonObject move = element.getAsJsonObject();
            String requested = move.has("toColor") ? move.get("toColor")
                .getAsString() : null;
            assertEquals(
                move.get("allowed")
                    .getAsBoolean(),
                HatchColors.matches(
                    move.get("hatch")
                        .getAsString(),
                    move.get("explicit")
                        .getAsBoolean(),
                    requested),
                move.toString());
        }
    }

    @Test
    void usesGtDyeOrder() {
        assertEquals("unknown", HatchColors.name(null));
        assertEquals("unknown", HatchColors.name(-2));
        assertEquals("uncolored", HatchColors.name(-1));
        assertEquals("black", HatchColors.name(0));
        assertEquals("red", HatchColors.name(1));
        assertEquals("white", HatchColors.name(15));
        assertEquals("unknown", HatchColors.name(16));
    }
}

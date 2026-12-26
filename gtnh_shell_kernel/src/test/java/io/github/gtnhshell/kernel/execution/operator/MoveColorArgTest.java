package io.github.gtnhshell.kernel.execution.operator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

/**
 * 目标颜色参数的边界单测：未传是默认，显式空串和非法名称都要报错。
 */
class MoveColorArgTest {

    @Test
    void absentAndJsonNullMeanDefault() {
        MoveOperator.ColorArg absent = MoveOperator.readColor(new JsonObject());
        assertTrue(absent.valid());
        assertNull(absent.value());

        JsonObject args = new JsonObject();
        args.add("toColor", JsonNull.INSTANCE);
        MoveOperator.ColorArg explicitNull = MoveOperator.readColor(args);
        assertTrue(explicitNull.valid());
        assertNull(explicitNull.value());
    }

    @Test
    void acceptsEveryCanonicalColorIncludingUncolored() {
        List<String> colors = List.of(
            "white",
            "orange",
            "magenta",
            "light_blue",
            "yellow",
            "lime",
            "pink",
            "gray",
            "light_gray",
            "cyan",
            "purple",
            "blue",
            "brown",
            "green",
            "red",
            "black",
            "uncolored");
        for (String color : colors) {
            JsonObject args = new JsonObject();
            args.addProperty("toColor", color);
            MoveOperator.ColorArg parsed = MoveOperator.readColor(args);
            assertTrue(parsed.valid(), color);
            assertEquals(color, parsed.value());
        }
    }

    @Test
    void rejectsExplicitEmptyNonStringAndInvalidNames() {
        for (String invalid : List.of("", "unknown", "scarlet", "17", "Red", " red", "red ")) {
            JsonObject args = new JsonObject();
            args.addProperty("toColor", invalid);
            MoveOperator.ColorArg parsed = MoveOperator.readColor(args);
            assertFalse(parsed.valid(), invalid);
            assertNull(parsed.value());
        }

        JsonObject numeric = new JsonObject();
        numeric.add("toColor", new JsonPrimitive(17));
        assertFalse(
            MoveOperator.readColor(numeric)
                .valid());

        JsonObject structured = new JsonObject();
        structured.add("toColor", new JsonObject());
        assertFalse(
            MoveOperator.readColor(structured)
                .valid());
    }
}

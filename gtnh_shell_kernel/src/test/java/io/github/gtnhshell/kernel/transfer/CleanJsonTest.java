package io.github.gtnhshell.kernel.transfer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonObject;

/** 清场回执：电路行与搬运行混排、截断与总数。 */
class CleanJsonTest {

    private static CleanJson.StepRow circuit(int previous) {
        return new CleanJson.StepRow("circuit", "h-8f3a", null, null, 0L, 0L, previous, null);
    }

    private static CleanJson.StepRow item() {
        return new CleanJson.StepRow("item", "item:minecraft:iron_ingot:0", null, "ae", 13L, 13L, null, null);
    }

    @Test
    void circuitRowKeepsPreviousAndChanged() {
        JsonObject json = CleanJson.success("b-1", List.of("ae"), List.of(circuit(5), item()), List.of(), 20, 13L, 0L);

        assertEquals(
            2,
            json.get("stepsTotal")
                .getAsInt());
        assertFalse(
            json.get("stepsTruncated")
                .getAsBoolean());
        JsonObject first = json.getAsJsonArray("steps")
            .get(0)
            .getAsJsonObject();
        assertEquals(
            "circuit",
            first.get("kind")
                .getAsString());
        assertEquals(
            5,
            first.get("previous")
                .getAsInt());
        assertTrue(
            first.get("changed")
                .getAsBoolean());
        assertFalse(first.has("requested"));
    }

    @Test
    void stepsLimitTruncatesButTotalStays() {
        JsonObject json = CleanJson.success("b-1", List.of("ae"), List.of(circuit(5), item()), List.of(), 1, 13L, 0L);

        assertEquals(
            2,
            json.get("stepsTotal")
                .getAsInt());
        assertTrue(
            json.get("stepsTruncated")
                .getAsBoolean());
        assertEquals(
            1,
            json.getAsJsonArray("steps")
                .size());
    }

    @Test
    void failureKeepsWrittenRows() {
        JsonObject json = CleanJson.failure("write_failed", "b-1", List.of(circuit(5)), List.of(), 1);

        assertEquals(
            "write_failed",
            json.get("code")
                .getAsString());
        assertEquals(
            1,
            json.getAsJsonArray("steps")
                .size());
    }
}

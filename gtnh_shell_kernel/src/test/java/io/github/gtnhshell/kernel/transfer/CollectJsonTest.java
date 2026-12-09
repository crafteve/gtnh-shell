package io.github.gtnhshell.kernel.transfer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * 回执投影：运行中与终态的形状、空清单恒为数组、清单截断。
 */
class CollectJsonTest {

    private static final CollectJson.Machine MACHINE = new CollectJson.Machine(
        "running",
        40,
        100,
        "success",
        "power",
        5,
        List.of(new CollectJson.Circuit("h-1", 5), new CollectJson.Circuit("h-2", 5)));

    @Test
    void runningCarriesProgressButNoStepsOrState() {
        JsonObject json = CollectJson.running(MACHINE, 2, rows("item:a:0", 64), List.of(), 3, 120L);
        assertFalse(json.has("state"));
        assertEquals(
            2,
            json.get("rounds")
                .getAsInt());
        JsonObject machine = json.getAsJsonObject("machine");
        assertEquals(
            "running",
            machine.get("phase")
                .getAsString());
        assertEquals(
            40,
            machine.getAsJsonObject("progress")
                .get("now")
                .getAsInt());
        assertEquals(
            100,
            machine.getAsJsonObject("progress")
                .get("total")
                .getAsInt());
        assertEquals(
            "success",
            machine.get("check")
                .getAsString());
        assertFalse(machine.has("shutdown"));
        assertEquals(
            3,
            json.get("idleTicks")
                .getAsInt());
        assertEquals(
            120L,
            json.get("elapsedSeconds")
                .getAsLong());
        assertFalse(json.has("steps"));
    }

    @Test
    void runningOmitsMachineWhenNeverRead() {
        JsonObject json = CollectJson.running(null, 0, List.of(), List.of(), 0, 0L);
        assertFalse(json.has("machine"));
        assertEquals(
            0,
            json.getAsJsonArray("collected")
                .size());
    }

    @Test
    void doneCarriesStateReasonAndScene() {
        JsonObject json = CollectJson.done(
            CollectReason.NO_INPUT,
            MACHINE,
            3,
            rows("item:a:0", 64),
            rows("item:b:0", 1),
            List.of(new StepRow("item", "item:a:0", null, "ae", 64L, 64L, null, null)),
            20);
        assertEquals(
            "done",
            json.get("state")
                .getAsString());
        assertEquals(
            CollectReason.NO_INPUT,
            json.get("reason")
                .getAsString());
        JsonObject machine = json.getAsJsonObject("machine");
        assertEquals(
            "power",
            machine.get("shutdown")
                .getAsString());
        assertEquals(
            5,
            machine.get("circuit")
                .getAsInt());
        assertEquals(
            2,
            machine.getAsJsonArray("circuits")
                .size());
        assertFalse(machine.has("progress"));
        assertEquals(
            1,
            json.get("stepCount")
                .getAsInt());
        assertEquals(
            1,
            json.get("stepsTotal")
                .getAsInt());
        assertFalse(
            json.get("stepsTruncated")
                .getAsBoolean());
    }

    @Test
    void failureOmitsStateAndKeepsReasonWithDetail() {
        JsonObject json = CollectJson
            .failure(CollectReason.MACHINE_MISSING, "unloaded", null, 0, List.of(), List.of(), List.of(), 20);
        assertFalse(json.has("state"));
        assertEquals(
            CollectReason.MACHINE_MISSING,
            json.get("reason")
                .getAsString());
        assertEquals(
            "unloaded",
            json.get("detail")
                .getAsString());
        assertFalse(json.has("machine"));
    }

    @Test
    void cancelledKeepsSceneButNoState() {
        JsonObject json = CollectJson.cancelled(null, 1, rows("item:a:0", 2), List.of(), List.of(), 20);
        assertFalse(json.has("state"));
        assertEquals(
            CollectReason.CANCELLED,
            json.get("reason")
                .getAsString());
        assertEquals(
            1,
            json.getAsJsonArray("collected")
                .size());
    }

    @Test
    void stepsAreTruncatedWithTotalAndFlag() {
        List<StepRow> steps = new ArrayList<>();
        for (int index = 0; index < 5; index++) {
            steps.add(new StepRow("item", "item:a:" + index, null, "ae", 1L, 1L, null, null));
        }
        JsonObject json = CollectJson.done(CollectReason.ENDED, null, 5, List.of(), List.of(), steps, 2);
        assertEquals(
            2,
            json.getAsJsonArray("steps")
                .size());
        assertEquals(
            5,
            json.get("stepsTotal")
                .getAsInt());
        assertTrue(
            json.get("stepsTruncated")
                .getAsBoolean());
    }

    @Test
    void zeroLimitStillReportsTotal() {
        JsonObject json = CollectJson.done(
            CollectReason.ENDED,
            null,
            1,
            List.of(),
            List.of(),
            List.of(new StepRow("item", "item:a:0", null, "ae", 1L, 1L, null, null)),
            0);
        assertEquals(
            0,
            json.getAsJsonArray("steps")
                .size());
        assertEquals(
            1,
            json.get("stepsTotal")
                .getAsInt());
        assertFalse(
            json.get("stepsTruncated")
                .getAsBoolean());
    }

    @Test
    void collectedAndUnexpectedAreAlwaysArrays() {
        JsonObject json = new JsonParser()
            .parse(
                CollectJson.done(CollectReason.MAX_ROUNDS, null, 0, List.of(), List.of(), List.of(), 20)
                    .toString())
            .getAsJsonObject();
        assertTrue(
            json.get("collected")
                .isJsonArray());
        assertTrue(
            json.get("unexpected")
                .isJsonArray());
        assertEquals(
            0,
            json.get("stepsTotal")
                .getAsInt());
    }

    private static List<CollectTally.Row> rows(String id, long count) {
        return List.of(new CollectTally.Row("item", id, id, count));
    }
}

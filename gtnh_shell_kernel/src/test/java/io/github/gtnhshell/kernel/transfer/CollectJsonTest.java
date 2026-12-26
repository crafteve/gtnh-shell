package io.github.gtnhshell.kernel.transfer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonObject;

/**
 * 回执投影：运行中与终态的形状、输入快照与截断、空清单恒为数组、步骤截断。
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
    void runningCarriesProgressButNoInputsOrStepsOrState() {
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
        assertFalse(json.has("inputs"));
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
    void doneCarriesStateReasonInputsAndScene() {
        JsonObject json = CollectJson
            .done(scene(CollectReason.NO_INPUT, MACHINE, rows("item:a:0", 64), List.of(), 1, oneStep(), 20));
        assertEquals(
            "done",
            json.get("state")
                .getAsString());
        assertEquals(
            CollectReason.NO_INPUT,
            json.get("reason")
                .getAsString());
        assertEquals(
            1,
            json.get("rounds")
                .getAsInt());
        assertEquals(
            1,
            json.getAsJsonArray("inputs")
                .size());
        assertEquals(
            1,
            json.get("inputsTotal")
                .getAsInt());
        assertFalse(
            json.get("inputsTruncated")
                .getAsBoolean());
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
    void inputsAreEmptyArrayWhenNothingLeft() {
        JsonObject json = CollectJson.done(scene(CollectReason.ENDED, null, List.of(), List.of(), 0, List.of(), 20));
        assertEquals(
            0,
            json.getAsJsonArray("inputs")
                .size());
        assertEquals(
            0,
            json.get("inputsTotal")
                .getAsInt());
        assertFalse(
            json.get("inputsTruncated")
                .getAsBoolean());
    }

    @Test
    void inputsAreCappedAtTwentyKinds() {
        List<CollectTally.Row> inputs = new ArrayList<>();
        for (int index = 0; index < 25; index++) {
            inputs.add(new CollectTally.Row("item", "item:k" + index, "料" + index, 1));
        }
        JsonObject json = CollectJson.done(scene(CollectReason.ENDED, null, inputs, List.of(), 0, List.of(), 20));
        assertEquals(
            CollectJson.INPUTS_LIMIT,
            json.getAsJsonArray("inputs")
                .size());
        assertEquals(
            25,
            json.get("inputsTotal")
                .getAsInt());
        assertTrue(
            json.get("inputsTruncated")
                .getAsBoolean());
    }

    @Test
    void failureOmitsStateAndKeepsReasonWithDetail() {
        JsonObject json = CollectJson
            .failure(scene(CollectReason.MACHINE_MISSING, null, List.of(), List.of(), 0, List.of(), 20));
        assertFalse(json.has("state"));
        assertEquals(
            CollectReason.MACHINE_MISSING,
            json.get("reason")
                .getAsString());
        assertFalse(json.has("machine"));
    }

    @Test
    void cancelledKeepsSceneButNoState() {
        JsonObject json = CollectJson
            .cancelled(scene(CollectReason.CANCELLED, null, rows("item:a:0", 2), List.of(), 1, oneStep(), 20));
        assertFalse(json.has("state"));
        assertEquals(
            CollectReason.CANCELLED,
            json.get("reason")
                .getAsString());
        assertEquals(
            1,
            json.getAsJsonArray("collected")
                .size());
        assertEquals(
            1,
            json.getAsJsonArray("inputs")
                .size());
    }

    @Test
    void stepsAreTruncatedWithTotalAndFlag() {
        List<StepRow> steps = new ArrayList<>();
        for (int index = 0; index < 5; index++) {
            steps.add(new StepRow("item", "item:a:" + index, null, "ae", 1L, 1L, null, null));
        }
        JsonObject json = CollectJson.done(scene(CollectReason.ENDED, null, List.of(), List.of(), 5, steps, 2));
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
        JsonObject json = CollectJson.done(scene(CollectReason.ENDED, null, List.of(), List.of(), 1, oneStep(), 0));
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
    void boundedDetailsPreserveTotalsAcrossTerminalStates() {
        for (int limit : List.of(0, 1, CleanLimits.MAX_STEPS_LIMIT)) {
            List<StepRow> kept = new ArrayList<>();
            for (int index = 0; index < limit; index++) {
                kept.add(new StepRow("item", "item:a:" + index, null, "ae", 1L, 1L, null, null));
            }
            for (int total : List.of(limit, limit + 1, 100_000)) {
                CollectJson.Scene scene = scene(CollectReason.ENDED, null, List.of(), List.of(), total, kept, limit);
                for (JsonObject json : List
                    .of(CollectJson.done(scene), CollectJson.failure(scene), CollectJson.cancelled(scene))) {
                    assertEquals(
                        total,
                        json.get("rounds")
                            .getAsInt());
                    assertEquals(
                        total,
                        json.get("stepCount")
                            .getAsInt());
                    assertEquals(
                        total,
                        json.get("stepsTotal")
                            .getAsInt());
                    assertEquals(
                        limit,
                        json.getAsJsonArray("steps")
                            .size());
                    assertEquals(
                        limit > 0 && total > limit,
                        json.get("stepsTruncated")
                            .getAsBoolean());
                }
            }
        }
    }

    @Test
    void collectedAndUnexpectedAreAlwaysArrays() {
        JsonObject json = CollectJson.done(scene(CollectReason.ENDED, null, List.of(), List.of(), 0, List.of(), 20));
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

    private static CollectJson.Scene scene(String reason, CollectJson.Machine machine, List<CollectTally.Row> inputs,
        List<CollectTally.Row> unexpected, int rounds, List<StepRow> steps, int stepsLimit) {
        return new CollectJson.Scene(
            reason,
            null,
            machine,
            rounds,
            inputs,
            rows("item:a:0", 1),
            unexpected,
            steps,
            stepsLimit);
    }

    private static List<StepRow> oneStep() {
        return List.of(new StepRow("item", "item:a:0", null, "ae", 64L, 64L, null, null));
    }

    private static List<CollectTally.Row> rows(String id, long count) {
        return List.of(new CollectTally.Row("item", id, id, count));
    }
}

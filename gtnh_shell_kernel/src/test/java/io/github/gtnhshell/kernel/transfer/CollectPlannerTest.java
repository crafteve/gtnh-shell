package io.github.gtnhshell.kernel.transfer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import io.github.gtnhshell.kernel.probe.MachinePhase;

/**
 * 值守收产物的判定核心：搬空前后、空闲计数、超时与轮次、expect 零命中。
 */
class CollectPlannerTest {

    private static final long STARTED = 1_000_000L;

    private static final CollectLimits LIMITS = CollectLimits.of(0, 1800, 20, 20);

    @Test
    void collectsWhileOutputHasContentAndResetsIdle() {
        Scene scene = new Scene();
        scene.outputEmpty = false;
        scene.idleTicks = 19;
        CollectPlanner.Decision decision = decide(scene);
        assertEquals(CollectPlanner.Action.COLLECT, decision.action());
        assertEquals(0, decision.idleTicks());
        assertTrue(decision.hadOutput());
    }

    @Test
    void timeoutEndsEvenWhileOutputHasContent() {
        Scene scene = new Scene();
        scene.outputEmpty = false;
        scene.rounds = 4;
        scene.hadOutput = true;
        scene.nowMillis = STARTED + 3_600_000L;
        CollectPlanner.Decision decision = decide(scene);
        assertEquals(CollectPlanner.Action.END_DONE, decision.action());
        assertEquals(CollectReason.TIMEOUT, decision.reason());
        // 这一批没搬空，不算一轮。
        assertEquals(4, decision.rounds());
        assertTrue(decision.hadOutput());
    }

    @Test
    void waitsForExpectedFinishOfRunningMachine() {
        Scene scene = new Scene();
        scene.phase = MachinePhase.RUNNING;
        scene.progressNow = 40;
        scene.progressTotal = 100;
        scene.nowTick = 7L;
        CollectPlanner.Decision decision = decide(scene);
        assertEquals(CollectPlanner.Action.WAIT, decision.action());
        assertEquals(67L, decision.nextProbeTick());
        assertEquals(0, decision.idleTicks());
    }

    @Test
    void clampsLongWaitToMaxTicks() {
        Scene scene = new Scene();
        scene.phase = MachinePhase.RUNNING;
        scene.progressNow = 0;
        scene.progressTotal = 50_000;
        scene.nowTick = 3L;
        assertEquals(3L + CollectPlanner.WAIT_MAX_TICKS, decide(scene).nextProbeTick());
    }

    @Test
    void waitsOneTickWhenProgressIsUnknown() {
        Scene scene = new Scene();
        scene.phase = MachinePhase.RUNNING;
        scene.nowTick = 3L;
        assertEquals(4L, decide(scene).nextProbeTick());
    }

    @Test
    void idleCountsAtMostOncePerTick() {
        Scene scene = new Scene();
        scene.idleTicks = 3;
        scene.idleTickStamp = 7L;
        scene.nowTick = 7L;
        CollectPlanner.Decision first = decide(scene);
        assertEquals(3, first.idleTicks());
        scene.idleTicks = first.idleTicks();
        scene.idleTickStamp = first.idleTickStamp();
        CollectPlanner.Decision second = decide(scene);
        assertEquals(3, second.idleTicks());
    }

    @Test
    void idleAccumulatesOnNextTick() {
        Scene scene = new Scene();
        scene.idleTicks = 3;
        scene.idleTickStamp = 6L;
        scene.nowTick = 7L;
        assertEquals(4, decide(scene).idleTicks());
    }

    @Test
    void endsWhenIdleReachesThreshold() {
        Scene scene = new Scene();
        scene.idleTicks = 19;
        scene.idleTickStamp = 6L;
        scene.nowTick = 7L;
        CollectPlanner.Decision decision = decide(scene);
        assertEquals(CollectPlanner.Action.END_DONE, decision.action());
        assertEquals(CollectReason.ENDED, decision.reason());
    }

    @Test
    void blockedMachineStillAccumulatesIdle() {
        Scene scene = new Scene();
        scene.phase = MachinePhase.BLOCKED;
        scene.check = "insufficient_energy";
        scene.idleTicks = 19;
        scene.idleTickStamp = 6L;
        scene.nowTick = 7L;
        CollectPlanner.Decision decision = decide(scene);
        assertEquals(CollectReason.STALLED, decision.reason());
    }

    @Test
    void stallReasonsFollowCheck() {
        Scene scene = new Scene();
        scene.idleTicks = 19;
        scene.idleTickStamp = 6L;
        scene.nowTick = 7L;
        scene.check = "insufficient_input";
        assertEquals(CollectReason.NO_INPUT, decide(scene).reason());
        scene.check = "no_recipe";
        assertEquals(CollectReason.NO_INPUT, decide(scene).reason());
        scene.check = "machine_output_full";
        assertEquals(CollectReason.STALLED, decide(scene).reason());
        scene.check = null;
        assertEquals(CollectReason.ENDED, decide(scene).reason());
    }

    @Test
    void timeoutWinsOverMaxRounds() {
        Scene scene = new Scene();
        scene.nowMillis = STARTED + 1_800_000L;
        scene.rounds = 4;
        scene.hadOutput = false;
        CollectPlanner.Decision decision = CollectPlanner.decide(scene.view(), CollectLimits.of(2, 1800, 20, 20));
        assertEquals(CollectPlanner.Action.END_DONE, decision.action());
        assertEquals(CollectReason.TIMEOUT, decision.reason());
    }

    @Test
    void maxRoundsEndsAtBatchBoundary() {
        Scene scene = new Scene();
        scene.rounds = 1;
        scene.hadOutput = true;
        CollectPlanner.Decision decision = CollectPlanner.decide(scene.view(), CollectLimits.of(2, 1800, 20, 20));
        assertEquals(CollectPlanner.Action.END_DONE, decision.action());
        assertEquals(CollectReason.MAX_ROUNDS, decision.reason());
        assertEquals(2, decision.rounds());
        assertFalse(decision.hadOutput());
    }

    @Test
    void roundsOnlyMoveWhenBatchEnds() {
        Scene scene = new Scene();
        scene.rounds = 5;
        scene.hadOutput = false;
        assertEquals(5, decide(scene).rounds());
    }

    @Test
    void zeroExpectHitFailsImmediately() {
        Scene scene = new Scene();
        scene.expectActive = true;
        scene.expectMiss = 3;
        CollectPlanner.Decision decision = decide(scene);
        assertEquals(CollectPlanner.Action.END_FAILED, decision.action());
        assertEquals(CollectReason.UNEXPECTED_OUTPUT, decision.reason());
    }

    @Test
    void expectWithAnyHitKeepsRunning() {
        Scene scene = new Scene();
        scene.expectActive = true;
        scene.expectHit = 1;
        scene.expectMiss = 100;
        assertEquals(CollectPlanner.Action.WAIT, decide(scene).action());
    }

    @Test
    void waitWhenNothingToJudgeYet() {
        Scene scene = new Scene();
        CollectPlanner.Decision decision = decide(scene);
        assertEquals(CollectPlanner.Action.WAIT, decision.action());
        assertEquals(1L, decision.nextProbeTick());
    }

    private static CollectPlanner.Decision decide(Scene scene) {
        return CollectPlanner.decide(scene.view(), LIMITS);
    }

    /** 测试用的现场构造器：只改关心的字段，其余取「输出已空、机器闲着、没配置 expect」。 */
    private static final class Scene {

        private boolean outputEmpty = true;
        private boolean hadOutput;
        private String phase = MachinePhase.IDLE;
        private String check;
        private int progressNow;
        private int progressTotal;
        private int rounds;
        private int idleTicks;
        private long idleTickStamp;
        private int expectHit;
        private int expectMiss;
        private boolean expectActive;
        private long nowTick;
        private long nowMillis = STARTED;

        private CollectPlanner.View view() {
            return new CollectPlanner.View(
                outputEmpty,
                hadOutput,
                phase,
                check,
                progressNow,
                progressTotal,
                rounds,
                idleTicks,
                idleTickStamp,
                expectHit,
                expectMiss,
                expectActive,
                STARTED,
                nowMillis,
                nowTick);
        }
    }
}

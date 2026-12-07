package io.github.gtnhshell.kernel.transfer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * 搬运规划的单测：只喂纯数据，不碰游戏。
 *
 * <p>
 * 覆盖严格模式的三种失败、正常配对的数量与条数、位置键收窄，以及流体「装了别的液体」的区分。
 */
class MovePlannerTest {

    /** 造一个物品请求。 */
    private static MoveRequest itemRequest(long count) {
        return new MoveRequest("item:minecraft:iron_ingot:0", false, count, null, "b-from", "b-to", null, null, 20, 64);
    }

    /** 造一个流体请求。 */
    private static MoveRequest fluidRequest(long count) {
        return new MoveRequest("fluid:water", true, count, null, "b-from", "b-to", null, null, 20, 64);
    }

    /** 造一个物品视图。 */
    private static EndpointView view(String id, boolean loaded, String code, EndpointView.Position... positions) {
        return new EndpointView(id, id, loaded, code, List.of(positions));
    }

    @Test
    void movesEverythingWhenBothSidesAreEnough() {
        EndpointView from = view(
            "b-from",
            true,
            null,
            EndpointView.item("3", 64, 0, 64, null),
            EndpointView.item("4", 36, 0, 64, null));
        EndpointView to = view(
            "b-to",
            true,
            null,
            EndpointView.item("5", 0, 32, 64, null),
            EndpointView.item("6", 0, 64, 64, null));

        MovePlan plan = MovePlanner.plan(from, to, itemRequest(80));

        assertTrue(plan.ok());
        assertEquals(100L, plan.available());
        assertEquals(96L, plan.capacity());
        assertEquals(80L, plan.willMove());
        assertEquals(
            3,
            plan.steps()
                .size());
        long total = 0L;
        for (MovePlan.Step step : plan.steps()) {
            total += step.amount();
        }
        assertEquals(80L, total);
    }

    @Test
    void refusesWhenSourceIsShort() {
        EndpointView from = view("b-from", true, null, EndpointView.item("3", 10, 0, 64, null));
        EndpointView to = view("b-to", true, null, EndpointView.item("5", 0, 64, 64, null));

        MovePlan plan = MovePlanner.plan(from, to, itemRequest(20));

        assertFalse(plan.ok());
        assertEquals("source_short", plan.failureCode());
        assertTrue(
            plan.steps()
                .isEmpty());
    }

    @Test
    void refusesWhenDestinationIsFull() {
        EndpointView from = view("b-from", true, null, EndpointView.item("3", 100, 0, 64, null));
        EndpointView to = view("b-to", true, null, EndpointView.item("5", 0, 40, 64, null));

        MovePlan plan = MovePlanner.plan(from, to, itemRequest(80));

        assertFalse(plan.ok());
        assertEquals("dest_full", plan.failureCode());
        assertEquals(0L, plan.willMove());
    }

    @Test
    void reportsRejectedWhenThereIsNoWritablePosition() {
        EndpointView from = view("b-from", true, null, EndpointView.item("3", 100, 0, 64, null));
        EndpointView to = view("b-to", true, null);

        MovePlan plan = MovePlanner.plan(from, to, itemRequest(10));

        assertFalse(plan.ok());
        assertEquals("dest_rejected", plan.failureCode());
    }

    @Test
    void reportsOfflineEndpointInsteadOfPretendingEmpty() {
        EndpointView from = view("b-from", false, "unloaded");
        EndpointView to = view("b-to", true, null, EndpointView.item("5", 0, 64, 64, null));

        MovePlan plan = MovePlanner.plan(from, to, itemRequest(10));

        assertFalse(plan.ok());
        assertEquals("unloaded", plan.failureCode());
    }

    @Test
    void reportsFluidMismatchWhenTheTankHoldsSomethingElse() {
        EndpointView from = view("b-from", true, null, EndpointView.fluid("fluid", 5000, 0, null));
        EndpointView to = view(
            "b-to",
            true,
            null,
            EndpointView.fluid(
                "fluid",
                0,
                0,
                io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.Content.fluid("fluid:lava", "熔岩", 5000)));

        MovePlan plan = MovePlanner.plan(from, to, fluidRequest(1000));

        assertFalse(plan.ok());
        assertEquals("fluid_mismatch", plan.failureCode());
    }

    @Test
    void restrictsCandidatesToOnePositionKey() {
        EndpointView from = view(
            "b-from",
            true,
            null,
            EndpointView.item("3", 64, 0, 64, null),
            EndpointView.item("4", 64, 0, 64, null));
        EndpointView to = view("b-to", true, null, EndpointView.item("5", 0, 128, 64, null));

        MovePlan plan = MovePlanner.plan(MovePlanner.restrict(from, "4"), to, itemRequest(64));

        assertTrue(plan.ok());
        assertEquals(
            1,
            plan.steps()
                .size());
        assertEquals(
            "4",
            plan.steps()
                .get(0)
                .fromKey());
    }
}

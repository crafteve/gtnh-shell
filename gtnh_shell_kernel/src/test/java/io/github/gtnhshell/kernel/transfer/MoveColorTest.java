package io.github.gtnhshell.kernel.transfer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

/**
 * 染色投料的纯单测：规划只投允许的颜色，冲突零步骤，执行取料前复核最新颜色。
 */
class MoveColorTest {

    /** 测试物品。 */
    private static final String ITEM = "item:minecraft:iron_ingot:0";

    /** 测试流体。 */
    private static final String FLUID = "fluid:water";

    private static MoveRequest itemRequest(long count, String toKey, String toColor) {
        return new MoveRequest(ITEM, false, count, null, "b-from", "b-to", null, toKey, 20, 64, toColor);
    }

    private static MoveRequest fluidRequest(long count, String toKey, String toColor) {
        return new MoveRequest(FLUID, true, count, null, "b-from", "b-to", null, toKey, 20, 64, toColor);
    }

    private static EndpointView source(EndpointView.Position... positions) {
        return new EndpointView("b-from", "来源", true, null, false, List.of(positions));
    }

    private static EndpointView multi(EndpointView.Position... positions) {
        return new EndpointView("b-to", "多方块", true, null, true, List.of(positions));
    }

    private static EndpointView plain(EndpointView.Position... positions) {
        return new EndpointView("b-to", "箱子", true, null, false, List.of(positions));
    }

    @Test
    void defaultOnlyUsesUncoloredHatchAndNeverSpillsIntoAnotherColor() {
        EndpointView from = source(EndpointView.item("3", 100, 0, 64, null));
        EndpointView to = multi(
            EndpointView.item("h-red:0", 0, 100, 64, null, "red"),
            EndpointView.item("h-clear:0", 0, 20, 64, null, "uncolored"));

        MovePlan plan = MovePlanner.plan(from, to, itemRequest(64, null, null));

        assertFalse(plan.ok());
        assertEquals("dest_full", plan.failureCode());
        assertEquals(100L, plan.available());
        assertEquals(20L, plan.capacity());
        assertTrue(
            plan.steps()
                .isEmpty());
    }

    @Test
    void defaultPicksUncoloredWhenTheRequestFits() {
        EndpointView from = source(EndpointView.item("3", 100, 0, 64, null));
        EndpointView to = multi(
            EndpointView.item("h-red:0", 0, 100, 64, null, "red"),
            EndpointView.item("h-clear:0", 0, 64, 64, null, "uncolored"));

        MovePlan plan = MovePlanner.plan(from, to, itemRequest(64, null, null));

        assertTrue(plan.ok());
        assertEquals(64L, plan.capacity());
        assertEquals(
            "h-clear:0",
            plan.steps()
                .get(0)
                .toKey());
    }

    @Test
    void explicitSlotAllowsColoredHatchWhenNoColorRequested() {
        EndpointView from = source(EndpointView.item("3", 64, 0, 64, null));
        EndpointView to = multi(EndpointView.item("h-red:0", 0, 64, 64, null, "red"));
        MoveRequest request = itemRequest(64, "h-red:0", null);
        EndpointView narrowed = MovePlanner.restrict(to, "h-red:0");

        assertTrue(narrowed.multiblock());
        MovePlan plan = MovePlanner.plan(from, narrowed, request);

        assertTrue(plan.ok());
        assertEquals(
            "h-red:0",
            plan.steps()
                .get(0)
                .toKey());
    }

    @Test
    void explicitSlotDoesNotOverrideExplicitColorConflict() {
        EndpointView from = source(EndpointView.item("3", 64, 0, 64, null));
        EndpointView to = multi(EndpointView.item("h-red:0", 0, 64, 64, null, "red"));
        MoveRequest request = itemRequest(64, "h-red:0", "blue");

        MovePlan plan = MovePlanner.plan(from, MovePlanner.restrict(to, "h-red:0"), request);

        assertEquals("color_conflict", plan.failureCode());
        assertTrue(
            plan.steps()
                .isEmpty());
        assertEquals(List.of(new HatchColor("h-red", "red")), plan.hatchColors());
    }

    @Test
    void explicitColorSelectsOnlyMatchingHatchAndDoesNotCrossColors() {
        EndpointView from = source(EndpointView.item("3", 100, 0, 64, null));
        EndpointView to = multi(
            EndpointView.item("h-red:0", 0, 50, 64, null, "red"),
            EndpointView.item("h-blue:0", 0, 100, 64, null, "blue"));

        MovePlan tooMuch = MovePlanner.plan(from, to, itemRequest(100, null, "red"));
        assertEquals("dest_full", tooMuch.failureCode());
        assertEquals(50L, tooMuch.capacity());
        assertTrue(
            tooMuch.steps()
                .isEmpty());

        MovePlan fits = MovePlanner.plan(from, to, itemRequest(50, null, "blue"));
        assertTrue(fits.ok());
        assertEquals(
            "h-blue:0",
            fits.steps()
                .get(0)
                .toKey());
    }

    @Test
    void explicitUncoloredStillRejectsColoredExplicitSlot() {
        EndpointView from = source(EndpointView.item("3", 64, 0, 64, null));
        EndpointView to = multi(EndpointView.item("h-red:0", 0, 64, 64, null, "red"));
        MoveRequest request = itemRequest(64, "h-red:0", "uncolored");

        MovePlan plan = MovePlanner.plan(from, MovePlanner.restrict(to, "h-red:0"), request);

        assertEquals("color_conflict", plan.failureCode());
        assertEquals(List.of(new HatchColor("h-red", "red")), plan.hatchColors());
    }

    @Test
    void colorConflictReturnsUniqueHatchesBeforeTaking() {
        EndpointView from = source(EndpointView.item("3", 100, 0, 64, null));
        EndpointView to = multi(
            EndpointView.item("h-red:0", 0, 32, 64, null, "red"),
            EndpointView.item("h-red:1", 0, 32, 64, null, "red"),
            EndpointView.item("h-blue:0", 0, 64, 64, null, "blue"));

        MovePlan plan = MovePlanner.plan(from, to, itemRequest(64, null, null));

        assertEquals("color_conflict", plan.failureCode());
        assertEquals(100L, plan.available());
        assertEquals(0L, plan.capacity());
        assertEquals(0L, plan.willMove());
        assertTrue(
            plan.steps()
                .isEmpty());
        assertEquals(List.of(new HatchColor("h-red", "red"), new HatchColor("h-blue", "blue")), plan.hatchColors());
    }

    @Test
    void fluidFollowsHatchColorAndCapacityDoesNotCrossColors() {
        EndpointView from = source(EndpointView.fluid("fluid", 2000, 0, null));
        EndpointView to = multi(
            EndpointView.fluid("h-red", 0, 1000, null, "red"),
            EndpointView.fluid("h-clear", 0, 500, null, "uncolored"));

        MovePlan defaultTooMuch = MovePlanner.plan(from, to, fluidRequest(800, null, null));
        assertEquals("dest_full", defaultTooMuch.failureCode());
        assertEquals(500L, defaultTooMuch.capacity());
        assertTrue(
            defaultTooMuch.steps()
                .isEmpty());

        MovePlan defaultFits = MovePlanner.plan(from, to, fluidRequest(500, null, null));
        assertTrue(defaultFits.ok());
        assertEquals(
            "h-clear",
            defaultFits.steps()
                .get(0)
                .toKey());

        MovePlan colored = MovePlanner.plan(from, to, fluidRequest(1000, null, "red"));
        assertTrue(colored.ok());
        assertEquals(
            "h-red",
            colored.steps()
                .get(0)
                .toKey());

        MovePlan conflict = MovePlanner.plan(from, to, fluidRequest(1000, null, "blue"));
        assertEquals("color_conflict", conflict.failureCode());
        assertEquals(
            List.of(new HatchColor("h-red", "red"), new HatchColor("h-clear", "uncolored")),
            conflict.hatchColors());
    }

    @Test
    void unknownHatchColorIsNotTreatedAsUncolored() {
        EndpointView from = source(EndpointView.item("3", 64, 0, 64, null));
        EndpointView to = multi(EndpointView.item("h-unknown:0", 0, 64, 64, null, "unknown"));

        MovePlan rejected = MovePlanner.plan(from, to, itemRequest(64, null, null));
        assertEquals("color_conflict", rejected.failureCode());
        assertEquals(List.of(new HatchColor("h-unknown", "unknown")), rejected.hatchColors());

        MovePlan explicit = MovePlanner
            .plan(from, MovePlanner.restrict(to, "h-unknown:0"), itemRequest(64, "h-unknown:0", null));
        assertTrue(explicit.ok());
    }

    @Test
    void preflightChecksLaterHatchesAndCombinedCapacityBeforeTaking() {
        MoveRequest request = itemRequest(64, null, null);
        RecordingFrom from = new RecordingFrom(source(EndpointView.item("3", 64, 0, 64, null)));
        FreshTo to = new FreshTo(
            multi(
                EndpointView.item("h-a:0", 0, 40, 64, null, "uncolored"),
                EndpointView.item("h-b:0", 0, 64, 64, null, "red")));
        MovePlan.Step first = new MovePlan.Step("3", "h-a:0", 32L, null);
        MovePlan changed = MovePlan
            .ok(request, 64L, 64L, 64L, List.of(first, new MovePlan.Step("3", "h-b:0", 32L, null)));
        MovePlan full = MovePlan.ok(request, 64L, 64L, 64L, List.of(first, first));
        assertEquals(
            "color_conflict",
            MoveExecutor.run(changed, request, from, to)
                .failureCode());
        assertEquals(
            "dest_full",
            MoveExecutor.run(full, request, from, to)
                .failureCode());
        assertEquals(0, from.takes);
    }

    @Test
    void rejectsInvalidColorAndColorOnPlainTarget() {
        EndpointView from = source(EndpointView.item("3", 64, 0, 64, null));
        EndpointView to = multi(EndpointView.item("h-red:0", 0, 64, 64, null, "red"));
        for (String invalid : List.of("", "Red", " red", "17", "unknown", "scarlet")) {
            MovePlan plan = MovePlanner.plan(from, to, itemRequest(64, null, invalid));
            assertEquals("bad_argument", plan.failureCode(), invalid);
            assertTrue(
                plan.hatchColors()
                    .isEmpty());
        }

        EndpointView plain = plain(EndpointView.item("5", 0, 64, 64, null));
        MovePlan unsupported = MovePlanner.plan(from, plain, itemRequest(64, null, "red"));
        assertEquals("bad_argument", unsupported.failureCode());
    }

    @Test
    void legacyRequestConstructorDelegatesToSafeDefault() {
        MoveRequest legacy = new MoveRequest(ITEM, false, 64L, null, "b-from", "b-to", null, null, 20, 64);
        assertNull(legacy.toColor());

        EndpointView from = source(EndpointView.item("3", 64, 0, 64, null));
        EndpointView to = multi(EndpointView.item("h-red:0", 0, 64, 64, null, "red"));
        MovePlan plan = MovePlanner.plan(from, to, legacy);

        assertEquals("color_conflict", plan.failureCode());
    }

    @Test
    void conflictJsonCarriesHatchColorOptions() {
        List<HatchColor> options = List.of(new HatchColor("h-red", "red"), new HatchColor("h-blue", "blue"));
        JsonObject json = MoveJson.failure("color_conflict", 64L, 64L, 0L, 0L, 0L, options);
        JsonArray array = json.getAsJsonArray("hatchColors");

        assertEquals(2, array.size());
        assertEquals(
            "h-red",
            array.get(0)
                .getAsJsonObject()
                .get("hatch")
                .getAsString());
        assertEquals(
            "red",
            array.get(0)
                .getAsJsonObject()
                .get("color")
                .getAsString());
        assertFalse(
            MoveJson.failure("dest_full", 64L, 64L, 0L, 0L, 0L)
                .has("hatchColors"));
    }

    @Test
    void executorRechecksItemColorBeforeTaking() {
        MoveRequest request = itemRequest(64, null, null);
        RecordingFrom from = new RecordingFrom(source(EndpointView.item("3", 64, 0, 64, null)));
        FreshTo to = new FreshTo(multi(EndpointView.item("h-red:0", 0, 64, 64, null, "red")));
        MovePlan plan = MovePlan.ok(request, 64L, 64L, 64L, List.of(new MovePlan.Step("3", "h-red:0", 64L, null)));

        MoveResult result = MoveExecutor.run(plan, request, from, to);

        assertEquals("color_conflict", result.failureCode());
        assertEquals(0L, result.moved());
        assertEquals(0, from.takes);
        assertEquals(List.of(new HatchColor("h-red", "red")), result.hatchColors());
    }

    @Test
    void executorRechecksFluidColorBeforeTaking() {
        MoveRequest request = fluidRequest(100, null, null);
        RecordingFrom from = new RecordingFrom(source(EndpointView.fluid("fluid", 100, 0, null)));
        FreshTo to = new FreshTo(multi(EndpointView.fluid("h-red", 0, 100, null, "red")));
        MovePlan plan = MovePlan
            .ok(request, 100L, 100L, 100L, List.of(new MovePlan.Step("fluid", "h-red", 100L, null)));

        MoveResult result = MoveExecutor.run(plan, request, from, to);

        assertEquals("color_conflict", result.failureCode());
        assertEquals(0L, result.moved());
        assertEquals(0, from.fluidTakes);
        assertEquals(List.of(new HatchColor("h-red", "red")), result.hatchColors());
    }

    @Test
    void executorStillAllowsExplicitColoredTargetAfterRecheck() {
        MoveRequest request = itemRequest(64, "h-red:0", null);
        RecordingFrom from = new RecordingFrom(source(EndpointView.item("3", 64, 0, 64, null)));
        FreshTo to = new FreshTo(multi(EndpointView.item("h-red:0", 0, 64, 64, null, "red")));
        MovePlan plan = MovePlan.ok(request, 64L, 64L, 64L, List.of(new MovePlan.Step("3", "h-red:0", 64L, null)));

        MoveResult result = MoveExecutor.run(plan, request, from, to);

        assertEquals("source_short", result.failureCode());
        assertEquals(1, from.takes);
    }

    @Test
    void executorFailsClosedWhenPlannedHatchIsMissingAtRecheck() {
        MoveRequest request = itemRequest(64, null, null);
        RecordingFrom from = new RecordingFrom(source(EndpointView.item("3", 64, 0, 64, null)));
        FreshTo to = new FreshTo(multi(EndpointView.item("h-clear:0", 0, 64, 64, null, "uncolored")));
        MovePlan plan = MovePlan.ok(request, 64L, 64L, 64L, List.of(new MovePlan.Step("3", "h-red:0", 64L, null)));

        MoveResult result = MoveExecutor.run(plan, request, from, to);

        assertEquals("color_conflict", result.failureCode());
        assertEquals(0L, result.moved());
        assertEquals(0, from.takes);
        assertTrue(
            result.hatchColors()
                .isEmpty());
    }

    @Test
    void executorFailsClosedWhenFreshTargetIsNoLongerMultiblock() {
        MoveRequest request = itemRequest(64, null, null);
        RecordingFrom from = new RecordingFrom(source(EndpointView.item("3", 64, 0, 64, null)));
        FreshTo to = new FreshTo(plain(EndpointView.item("h-red:0", 0, 64, 64, null)));
        MovePlan plan = MovePlan.ok(request, 64L, 64L, 64L, List.of(new MovePlan.Step("3", "h-red:0", 64L, null)));

        MoveResult result = MoveExecutor.run(plan, request, from, to);

        assertEquals("color_conflict", result.failureCode());
        assertEquals(0L, result.moved());
        assertEquals(0, from.takes);
    }

    @Test
    void executorRejectsColorWhenFreshTargetIsNoLongerMultiblock() {
        MoveRequest request = itemRequest(64, null, "red");
        RecordingFrom from = new RecordingFrom(source(EndpointView.item("3", 64, 0, 64, null)));
        FreshTo to = new FreshTo(plain(EndpointView.item("h-red:0", 0, 64, 64, null)));
        MovePlan plan = MovePlan.ok(request, 64L, 64L, 64L, List.of(new MovePlan.Step("3", "h-red:0", 64L, null)));

        MoveResult result = MoveExecutor.run(plan, request, from, to);

        assertEquals("bad_argument", result.failureCode());
        assertEquals(0L, result.moved());
        assertEquals(0, from.takes);
    }

    /** 只记账、不真正取东西的来源。 */
    private static final class RecordingFrom implements IEndpoint {

        private final EndpointView view;
        private int takes;
        private int fluidTakes;

        private RecordingFrom(EndpointView view) {
            this.view = view;
        }

        @Override
        public String id() {
            return view.id();
        }

        @Override
        public String name() {
            return view.name();
        }

        @Override
        public EndpointView view(MoveRequest request, boolean asTarget) {
            return view;
        }

        @Override
        public ItemStack take(MoveRequest request, String key, int amount) {
            takes++;
            return null;
        }

        @Override
        public int put(String key, ItemStack stack) {
            return 0;
        }

        @Override
        public FluidStack takeFluid(MoveRequest request, String key, int amount) {
            fluidTakes++;
            return null;
        }

        @Override
        public int putFluid(String key, FluidStack stack) {
            return 0;
        }
    }

    /** 执行前返回最新颜色的目标。 */
    private static final class FreshTo implements IEndpoint {

        private final EndpointView view;

        private FreshTo(EndpointView view) {
            this.view = view;
        }

        @Override
        public String id() {
            return view.id();
        }

        @Override
        public String name() {
            return view.name();
        }

        @Override
        public EndpointView view(MoveRequest request, boolean asTarget) {
            return view;
        }

        @Override
        public ItemStack take(MoveRequest request, String key, int amount) {
            return null;
        }

        @Override
        public int put(String key, ItemStack stack) {
            return stack == null ? 0 : stack.stackSize;
        }

        @Override
        public FluidStack takeFluid(MoveRequest request, String key, int amount) {
            return null;
        }

        @Override
        public int putFluid(String key, FluidStack stack) {
            return stack == null ? 0 : stack.amount;
        }
    }
}

package io.github.gtnhshell.kernel.wand;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import io.github.gtnhshell.kernel.console.Binding;

/** 绑定杖快照的纯逻辑测试：按当前维度筛选、配对身份核对、防御性复制与版本比较。 */
class WandStateTest {

    @Test
    void bindingsInKeepsOnlyRequestedDimensionInOrder() {
        Binding overworldFirst = new Binding("b-1", 0, 1, 64, 3);
        Binding netherSameCoordinates = new Binding("b-2", -1, 1, 64, 3);
        Binding overworldSecond = new Binding("b-3", 0, 5, 64, 7);
        WandState state = new WandState(
            "console-a",
            true,
            0,
            10,
            70,
            20,
            5,
            List.of(overworldFirst, netherSameCoordinates, overworldSecond));

        assertEquals(List.of(overworldFirst, overworldSecond), state.bindingsIn(0));
        assertEquals(List.of(netherSameCoordinates), state.bindingsIn(-1));
        assertTrue(
            state.bindingsIn(7)
                .isEmpty());
    }

    @Test
    void matchesRequiresTokenDimensionAndCoordinates() {
        WandState state = new WandState("console-a", true, 0, 10, 70, 20, 2, List.of());

        assertTrue(state.matches("console-a", 0, 10, 70, 20));
        assertFalse(state.matches("console-b", 0, 10, 70, 20));
        assertFalse(state.matches("console-a", -1, 10, 70, 20));
        assertFalse(state.matches("console-a", 0, 11, 70, 20));
        assertFalse(state.matches("console-a", 0, 10, 71, 20));
        assertFalse(state.matches("console-a", 0, 10, 70, 21));
    }

    @Test
    void unavailableSnapshotHasNoTargets() {
        WandState state = WandState.unavailable("console-a", 0, 10, 70, 20);

        assertFalse(state.available());
        assertEquals(0, state.revision());
        assertTrue(
            state.bindings()
                .isEmpty());
        assertTrue(
            state.bindingsIn(0)
                .isEmpty());
        assertTrue(state.matches("console-a", 0, 10, 70, 20));
    }

    @Test
    void constructorCopiesBindingsAndRejectsChanges() {
        List<Binding> source = new ArrayList<>();
        Binding binding = new Binding("b-1", 0, 1, 64, 0);
        source.add(binding);
        WandState state = new WandState("console-a", true, 0, 10, 70, 20, 1, source);

        source.clear();

        assertEquals(List.of(binding), state.bindings());
        assertThrows(
            UnsupportedOperationException.class,
            () -> state.bindings()
                .add(binding));
    }

    @Test
    void equalityComparesRevisionBindingsAndAvailability() {
        Binding binding = new Binding("b-1", 0, 1, 64, 0);
        WandState first = new WandState("console-a", true, 0, 10, 70, 20, 1, List.of(binding));
        WandState same = new WandState("console-a", true, 0, 10, 70, 20, 1, List.of(new Binding("b-1", 0, 1, 64, 0)));
        WandState nextRevision = new WandState("console-a", true, 0, 10, 70, 20, 2, List.of(binding));
        WandState unavailable = WandState.unavailable("console-a", 0, 10, 70, 20);

        assertEquals(first, same);
        assertNotEquals(first, nextRevision);
        assertNotEquals(first, unavailable);
    }
}

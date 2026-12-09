package io.github.gtnhshell.kernel.probe;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * 单方块罐区间划分：双开关、单开关、读不到时的退回规则。
 */
class TankLayoutTest {

    @Test
    void bothSwitchesSplitFirstTankToInput() {
        TankLayout.Range in = TankLayout.input(true, true, 2);
        TankLayout.Range out = TankLayout.output(true, true, 5);
        assertEquals(0, in.start());
        assertEquals(1, in.count());
        assertEquals(1, out.start());
        assertEquals(4, out.count());
        assertEquals(5, out.end());
    }

    @Test
    void outputOnlyTakesWholeBlock() {
        TankLayout.Range in = TankLayout.input(false, true, 3);
        TankLayout.Range out = TankLayout.output(false, true, 3);
        assertTrue(in.isEmpty());
        assertEquals(0, out.start());
        assertEquals(3, out.count());
    }

    @Test
    void inputOnlyLeavesNoOutputTank() {
        TankLayout.Range in = TankLayout.input(true, false, 2);
        TankLayout.Range out = TankLayout.output(true, false, 2);
        assertEquals(2, in.count());
        assertTrue(out.isEmpty());
    }

    @Test
    void unknownSwitchesGuessByCount() {
        TankLayout.Range in = TankLayout.input(null, null, 2);
        TankLayout.Range out = TankLayout.output(null, null, 2);
        assertEquals(1, in.count());
        assertEquals(1, out.start());
        assertEquals(1, out.count());
    }

    @Test
    void unknownSwitchesWithSingleTankTreatAsInput() {
        TankLayout.Range out = TankLayout.output(null, null, 1);
        assertTrue(out.isEmpty());
        assertFalse(
            TankLayout.input(null, null, 1)
                .isEmpty());
    }

    @Test
    void emptyBlockHasEmptyRanges() {
        assertTrue(
            TankLayout.input(true, true, 0)
                .isEmpty());
        assertTrue(
            TankLayout.output(true, true, 0)
                .isEmpty());
    }
}

package io.github.gtnhshell.kernel.identity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** 仓 id 的形状与稳定性。 */
class HatchIdsTest {

    @Test
    void isStableAndWellFormed() {
        String first = HatchIds.of(-19, 66, 18);
        assertEquals(first, HatchIds.of(-19, 66, 18));
        assertTrue(first.startsWith("h-"));
        assertEquals(6, first.length());
    }

    @Test
    void differsByCoordinate() {
        assertNotEquals(HatchIds.of(0, 0, 0), HatchIds.of(1, 0, 0));
        assertNotEquals(HatchIds.of(0, 0, 0), HatchIds.of(0, 1, 0));
        assertNotEquals(HatchIds.of(0, 0, 0), HatchIds.of(0, 0, 1));
    }
}

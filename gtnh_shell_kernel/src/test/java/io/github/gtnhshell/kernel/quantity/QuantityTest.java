package io.github.gtnhshell.kernel.quantity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** 数量压缩的边界与单位。 */
class QuantityTest {

    @Test
    void keepsSmallNumbersExact() {
        assertEquals("0", Quantity.text(0L));
        assertEquals("64", Quantity.text(64L));
        assertEquals("9999", Quantity.text(9999L));
        assertFalse(Quantity.isCompact(9999L));
    }

    @Test
    void compactsFromTenThousand() {
        assertEquals("10.0k", Quantity.text(10000L));
        assertEquals("13.0k", Quantity.text(12960L));
        assertEquals("1.30M", Quantity.text(1300000L));
        assertEquals("4.50P", Quantity.text(4503599627370495L));
        assertTrue(Quantity.isCompact(10000L));
    }

    @Test
    void handlesNegativeAndBoundaries() {
        assertEquals("-13.0k", Quantity.text(-12960L));
        assertEquals("1.00M", Quantity.text(999999L));
        assertEquals("1.00G", Quantity.text(1000000000L));
    }
}

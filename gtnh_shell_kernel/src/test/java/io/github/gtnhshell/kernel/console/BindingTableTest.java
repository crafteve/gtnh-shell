package io.github.gtnhshell.kernel.console;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** 绑定表的纯逻辑测试：双索引、版本号、上限与幂等。 */
class BindingTableTest {

    @Test
    void idAndPositionPointAtEachOther() {
        BindingTable table = new BindingTable();
        Binding binding = new Binding("b-00000001", 0, 10, 64, -3);

        assertTrue(table.add(binding));
        assertEquals(binding, table.byId("b-00000001"));
        assertEquals(binding, table.at(0, 10, 64, -3));
        assertNull(table.at(0, 10, 64, -4));
        assertNull(table.byId("b-nope"));
        assertEquals(1, table.size());
    }

    @Test
    void versionGrowsOnEveryChange() {
        BindingTable table = new BindingTable();
        int start = table.version();

        table.add(new Binding("b-1", 0, 1, 0, 0));
        int afterAdd = table.version();
        assertTrue(afterAdd > start);

        table.removeAt(0, 1, 0, 0);
        assertTrue(table.version() > afterAdd);

        int beforeClear = table.version();
        table.clear();
        assertTrue(table.version() > beforeClear);
    }

    @Test
    void rejectedChangeDoesNotTouchVersion() {
        BindingTable table = new BindingTable();
        table.add(new Binding("b-1", 0, 1, 0, 0));
        int version = table.version();

        assertFalse(table.add(new Binding("b-1", 0, 2, 0, 0)));
        assertFalse(table.add(new Binding("b-2", 0, 1, 0, 0)));
        assertNull(table.removeAt(0, 9, 9, 9));
        assertEquals(version, table.version());
    }

    @Test
    void removingFreesBothIdAndPosition() {
        BindingTable table = new BindingTable();
        table.add(new Binding("b-1", 0, 1, 0, 0));

        Binding removed = table.removeAt(0, 1, 0, 0);

        assertNotNull(removed);
        assertEquals("b-1", removed.id());
        assertNull(table.byId("b-1"));
        assertNull(table.at(0, 1, 0, 0));
        assertEquals(0, table.size());
    }

    @Test
    void differentDimensionsAreDifferentPositions() {
        BindingTable table = new BindingTable();
        table.add(new Binding("b-1", 0, 1, 0, 0));

        assertTrue(table.add(new Binding("b-2", 180, 1, 0, 0)));
        assertEquals(2, table.size());
        assertEquals(
            "b-2",
            table.at(180, 1, 0, 0)
                .id());
    }

    @Test
    void removingOneDimensionKeepsSameCoordinatesInAnother() {
        BindingTable table = new BindingTable();
        Binding overworld = new Binding("b-1", 0, 1, 64, 3);
        Binding nether = new Binding("b-2", -1, 1, 64, 3);
        assertTrue(table.add(overworld));
        assertTrue(table.add(nether));

        assertEquals(nether, table.removeAt(-1, 1, 64, 3));
        assertEquals(overworld, table.at(0, 1, 64, 3));
        assertNull(table.at(-1, 1, 64, 3));
        assertEquals(1, table.size());
    }

    @Test
    void fullTableRejectsNewBindings() {
        BindingTable table = new BindingTable();
        for (int i = 0; i < BindingTable.MAX_BINDINGS; i++) {
            assertTrue(table.add(new Binding("b-" + i, 0, i, 0, 0)));
        }

        assertTrue(table.isFull());
        assertFalse(table.add(new Binding("b-overflow", 0, 9999, 0, 0)));
        assertEquals(BindingTable.MAX_BINDINGS, table.size());
    }

    @Test
    void emptyIdIsRejected() {
        BindingTable table = new BindingTable();

        assertFalse(table.add(new Binding("", 0, 1, 0, 0)));
        assertEquals(0, table.size());
    }

    @Test
    void allKeepsInsertionOrder() {
        BindingTable table = new BindingTable();
        table.add(new Binding("b-1", 0, 1, 0, 0));
        table.add(new Binding("b-2", 0, 2, 0, 0));

        assertEquals(
            "b-1",
            table.all()
                .get(0)
                .id());
        assertEquals(
            "b-2",
            table.all()
                .get(1)
                .id());
    }
}

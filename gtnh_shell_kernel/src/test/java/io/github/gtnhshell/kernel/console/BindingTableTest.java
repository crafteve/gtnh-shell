package io.github.gtnhshell.kernel.console;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** 绑定表的纯逻辑测试：双索引、版本号、序号按空缺分配、上限与幂等。 */
class BindingTableTest {

    @Test
    void nameAndPositionPointAtEachOther() {
        BindingTable table = new BindingTable();
        Binding binding = new Binding("chest-none-1", 0, 10, 64, -3);

        assertTrue(table.add(binding));
        assertEquals(binding, table.byName("chest-none-1"));
        assertEquals(binding, table.at(0, 10, 64, -3));
        assertNull(table.at(0, 10, 64, -4));
        assertNull(table.byName("nope"));
        assertEquals(1, table.size());
    }

    @Test
    void versionGrowsOnEveryChange() {
        BindingTable table = new BindingTable();
        int start = table.version();

        table.add(new Binding("a-none-1", 0, 1, 0, 0));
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
        table.add(new Binding("a-none-1", 0, 1, 0, 0));
        int version = table.version();

        assertFalse(table.add(new Binding("a-none-1", 0, 2, 0, 0)));
        assertFalse(table.add(new Binding("b-none-1", 0, 1, 0, 0)));
        assertNull(table.removeAt(0, 9, 9, 9));
        assertEquals(version, table.version());
    }

    @Test
    void serialUsesFirstFreeSlot() {
        BindingTable table = new BindingTable();
        table.add(new Binding("chest-none-1", 0, 1, 0, 0));
        table.add(new Binding("chest-none-3", 0, 3, 0, 0));

        assertEquals("chest-none-2", table.allocate("chest-none"));
    }

    @Test
    void serialStartsAtOne() {
        BindingTable table = new BindingTable();

        assertEquals("chest-none-1", table.allocate("chest-none"));
    }

    @Test
    void removingFreesBothNameAndPosition() {
        BindingTable table = new BindingTable();
        table.add(new Binding("chest-none-1", 0, 1, 0, 0));

        Binding removed = table.removeAt(0, 1, 0, 0);

        assertNotNull(removed);
        assertEquals("chest-none-1", removed.name());
        assertNull(table.byName("chest-none-1"));
        assertNull(table.at(0, 1, 0, 0));
        assertEquals(0, table.size());
        assertEquals("chest-none-1", table.allocate("chest-none"));
    }

    @Test
    void differentDimensionsAreDifferentPositions() {
        BindingTable table = new BindingTable();
        table.add(new Binding("chest-none-1", 0, 1, 0, 0));

        assertTrue(table.add(new Binding("chest-none-2", 180, 1, 0, 0)));
        assertEquals(2, table.size());
        assertEquals(
            "chest-none-2",
            table.at(180, 1, 0, 0)
                .name());
    }

    @Test
    void fullTableRejectsNewBindings() {
        BindingTable table = new BindingTable();
        for (int i = 0; i < BindingTable.MAX_BINDINGS; i++) {
            assertTrue(table.add(new Binding("chest-none-" + i, 0, i, 0, 0)));
        }

        assertTrue(table.isFull());
        assertFalse(table.add(new Binding("overflow", 0, 9999, 0, 0)));
        assertEquals(BindingTable.MAX_BINDINGS, table.size());
    }

    @Test
    void emptyNameIsRejected() {
        BindingTable table = new BindingTable();

        assertFalse(table.add(new Binding("", 0, 1, 0, 0)));
        assertEquals(0, table.size());
    }

    @Test
    void allKeepsInsertionOrder() {
        BindingTable table = new BindingTable();
        table.add(new Binding("b-none-1", 0, 1, 0, 0));
        table.add(new Binding("a-none-1", 0, 2, 0, 0));

        assertEquals(
            "b-none-1",
            table.all()
                .get(0)
                .name());
        assertEquals(
            "a-none-1",
            table.all()
                .get(1)
                .name());
    }
}

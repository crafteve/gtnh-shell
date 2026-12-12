package io.github.gtnhshell.kernel.probe;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import net.minecraft.tileentity.TileEntity;

import org.junit.jupiter.api.Test;

import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.Content;

/**
 * 抽屉真实数量：按抽屉接口校正，口径对不上就原样返回，绝不猜。
 */
class DrawerReaderTest {

    /** 一个四个抽屉的假方块实体。 */
    public static class FakeDrawer extends TileEntity {

        private final Handle[] drawers = { new Handle(128), new Handle(64), new Handle(1), new Handle(4096) };

        /** 抽屉数。 */
        public int getDrawerCount() {
            return drawers.length;
        }

        /** 取一个抽屉。 */
        public Handle getDrawer(int slot) {
            return drawers[slot];
        }
    }

    /** 一个假抽屉。 */
    public static class Handle {

        private final int count;

        Handle(int count) {
            this.count = count;
        }

        /** 真实数量。 */
        public int getStoredItemCount() {
            return count;
        }
    }

    @Test
    void readsEveryDrawerCount() {
        assertArrayEquals(new long[] { 128L, 64L, 1L, 4096L }, DrawerReader.counts(new FakeDrawer(), 4));
    }

    @Test
    void refusesWhenDrawerCountDoesNotMatchSlots() {
        assertNull(DrawerReader.counts(new FakeDrawer(), 3));
        assertNull(DrawerReader.counts(new FakeDrawer(), 0));
        assertNull(DrawerReader.counts(null, 4));
    }

    @Test
    void replacesCappedCountAndKeepsRest() {
        Content capped = Content.item("item:minecraft:iron_ingot:0", "铁锭", 64, "nbt");
        Content truth = DrawerReader.truth(new long[] { 128L }, 0, capped);
        assertEquals(128, truth.count());
        assertEquals("铁锭", truth.itemName());
        assertEquals("nbt", truth.nbt());
    }

    @Test
    void leavesContentAloneWhenNothingToCorrect() {
        Content capped = Content.item("item:minecraft:iron_ingot:0", "铁锭", 64);
        assertSame(capped, DrawerReader.truth(null, 0, capped));
        assertSame(capped, DrawerReader.truth(new long[] { 64L }, 0, capped));
        assertSame(capped, DrawerReader.truth(new long[] { 0L }, 0, capped));
        assertSame(capped, DrawerReader.truth(new long[] { 1L }, 5, capped));
        assertNull(DrawerReader.truth(new long[] { 1L }, 0, null));
    }
}

package io.github.gtnhshell.kernel.transfer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.Test;

/**
 * 电路槽读取：空槽按 0 号记、写进去的是什么就读回什么、读不到才是 null。
 */
class CircuitReaderTest {

    @Test
    void emptySlotReadsAsZero() {
        assertEquals(0, CircuitReader.readSlot(new FakeInventory(4), 0));
    }

    @Test
    void writtenCircuitReadsBackTheSameValue() {
        // 单位测试环境里构造不了 GT 的集成电板（需要 jvmdg 运行时桩），这里用同一份
        // CircuitValue 的旧式 NBT 路径验证「写进哪一格、就读回哪一格的值」。
        FakeInventory inventory = new FakeInventory(4);
        ItemStack stack = new ItemStack(new Item(), 1, 0);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("configuration", 7);
        stack.setTagCompound(tag);
        inventory.setInventorySlotContents(2, stack);
        assertEquals(7, CircuitReader.readSlot(inventory, 2));
        assertEquals(0, CircuitReader.readSlot(inventory, 0));
    }

    @Test
    void outOfRangeSlotIsUnknown() {
        FakeInventory inventory = new FakeInventory(4);
        assertNull(CircuitReader.readSlot(inventory, -1));
        assertNull(CircuitReader.readSlot(inventory, 4));
    }

    @Test
    void missingInventoryIsUnknown() {
        assertNull(CircuitReader.readSlot(null, 0));
    }

    /** 只实现读取所需的最小库存。 */
    private static final class FakeInventory implements IInventory {

        private final ItemStack[] stacks;

        private FakeInventory(int size) {
            stacks = new ItemStack[size];
        }

        @Override
        public int getSizeInventory() {
            return stacks.length;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return stacks[slot];
        }

        @Override
        public ItemStack decrStackSize(int slot, int amount) {
            return null;
        }

        @Override
        public ItemStack getStackInSlotOnClosing(int slot) {
            return null;
        }

        @Override
        public void setInventorySlotContents(int slot, ItemStack stack) {
            stacks[slot] = stack;
        }

        @Override
        public String getInventoryName() {
            return "fake";
        }

        @Override
        public boolean hasCustomInventoryName() {
            return false;
        }

        @Override
        public int getInventoryStackLimit() {
            return 64;
        }

        @Override
        public void markDirty() {}

        @Override
        public boolean isUseableByPlayer(EntityPlayer player) {
            return true;
        }

        @Override
        public void openInventory() {}

        @Override
        public void closeInventory() {}

        @Override
        public boolean isItemValidForSlot(int slot, ItemStack stack) {
            return true;
        }
    }
}

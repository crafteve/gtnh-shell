package io.github.gtnhshell.kernel.probe;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.Test;

/** 电路值读取：空槽、非电路、旧式 NBT 三条路径。 */
class CircuitValueTest {

    @Test
    void nullStackHasNoValue() {
        assertNull(CircuitValue.of(null));
    }

    @Test
    void plainItemHasNoValue() {
        assertNull(CircuitValue.of(new ItemStack(new Item(), 1, 0)));
    }

    @Test
    void legacyNbtConfigurationIsRead() {
        ItemStack stack = new ItemStack(new Item(), 1, 0);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("configuration", 7);
        stack.setTagCompound(tag);

        assertEquals(7, CircuitValue.of(stack));
    }
}

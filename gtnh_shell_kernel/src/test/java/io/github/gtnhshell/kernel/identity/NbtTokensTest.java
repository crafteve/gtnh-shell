package io.github.gtnhshell.kernel.identity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

import org.junit.jupiter.api.Test;

/** NBT token：键顺序不影响结果，不同内容给不同 token。 */
class NbtTokensTest {

    @Test
    void emptyTagHasNoToken() {
        assertNull(NbtTokens.of(null));
        assertNull(NbtTokens.of(new NBTTagCompound()));
    }

    @Test
    void tokenIgnoresKeyOrder() {
        NBTTagCompound first = new NBTTagCompound();
        first.setInteger("a", 1);
        first.setString("b", "x");

        NBTTagCompound second = new NBTTagCompound();
        second.setString("b", "x");
        second.setInteger("a", 1);

        assertEquals(NbtTokens.of(first), NbtTokens.of(second));
    }

    @Test
    void differentValueGivesDifferentToken() {
        NBTTagCompound first = new NBTTagCompound();
        first.setInteger("a", 1);

        NBTTagCompound second = new NBTTagCompound();
        second.setInteger("a", 2);

        assertNotEquals(NbtTokens.of(first), NbtTokens.of(second));
    }

    @Test
    void listOrderMatters() {
        NBTTagCompound first = new NBTTagCompound();
        NBTTagList listA = new NBTTagList();
        listA.appendTag(new NBTTagCompound());
        first.setTag("l", listA);

        NBTTagCompound second = new NBTTagCompound();
        NBTTagList listB = new NBTTagList();
        second.setTag("l", listB);

        assertNotEquals(NbtTokens.of(first), NbtTokens.of(second));
    }

    @Test
    void tokenIsEightLowercaseHex() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("charge", 10000);

        String token = NbtTokens.of(tag);

        assertEquals(8, token.length());
        assertEquals(token.toLowerCase(), token);
    }
}

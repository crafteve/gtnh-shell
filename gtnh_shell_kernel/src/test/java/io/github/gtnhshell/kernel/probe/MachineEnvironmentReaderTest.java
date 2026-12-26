package io.github.gtnhshell.kernel.probe;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;
import java.util.stream.Collectors;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonObject;

import gregtech.api.interfaces.ICleanroom;
import gregtech.api.interfaces.IConfigurationCircuitSupport;
import gregtech.api.util.FakeCleanroom;

/**
 * 机器环境读取：虚拟电路四态、超净间七态、百分比与豁免口径，以及非 GT 省略语义。
 */
class MachineEnvironmentReaderTest {

    @Test
    void virtualCircuitRowsKeepExactShapeAndFourStates() {
        FakeCircuitSupport support = new FakeCircuitSupport(true, 2, false);
        FakeInventory inventory = new FakeInventory(4);

        JsonObject empty = MachineEnvironmentReader.circuitRow("h-0001", support, inventory);
        assertEquals(Set.of("hatch", "slot", "supported", "circuit", "status"), keys(empty));
        assertEquals(
            "h-0001",
            empty.get("hatch")
                .getAsString());
        assertEquals(
            2,
            empty.get("slot")
                .getAsInt());
        assertTrue(
            empty.get("supported")
                .getAsBoolean());
        assertEquals(
            0,
            empty.get("circuit")
                .getAsInt());
        assertEquals(
            "empty",
            empty.get("status")
                .getAsString());

        inventory.setInventorySlotContents(2, circuit(7));
        JsonObject configured = MachineEnvironmentReader.circuitRow("h-0001", support, inventory);
        assertTrue(
            configured.get("supported")
                .getAsBoolean());
        assertEquals(
            7,
            configured.get("circuit")
                .getAsInt());
        assertEquals(
            "configured",
            configured.get("status")
                .getAsString());

        inventory.setInventorySlotContents(2, new ItemStack(new Item(), 1, 0));
        JsonObject material = MachineEnvironmentReader.circuitRow("h-0001", support, inventory);
        assertTrue(
            material.get("supported")
                .getAsBoolean());
        assertTrue(
            material.get("circuit")
                .isJsonNull());
        assertEquals(
            "unknown",
            material.get("status")
                .getAsString());

        JsonObject noInventory = MachineEnvironmentReader.circuitRow("h-0001", support, null);
        assertTrue(
            noInventory.get("supported")
                .getAsBoolean());
        assertTrue(
            noInventory.get("circuit")
                .isJsonNull());
        assertEquals(
            "unknown",
            noInventory.get("status")
                .getAsString());
    }

    @Test
    void unsupportedAndUnreadableSelectionAreDistinct() {
        FakeInventory inventory = new FakeInventory(8);
        FakeCircuitSupport disabled = new FakeCircuitSupport(false, 4, false);
        JsonObject unsupported = MachineEnvironmentReader.circuitRow(null, disabled, inventory);
        assertTrue(
            unsupported.get("hatch")
                .isJsonNull());
        assertEquals(
            4,
            unsupported.get("slot")
                .getAsInt());
        assertFalse(
            unsupported.get("supported")
                .getAsBoolean());
        assertTrue(
            unsupported.get("circuit")
                .isJsonNull());
        assertEquals(
            "unsupported",
            unsupported.get("status")
                .getAsString());

        FakeCircuitSupport throwing = new FakeCircuitSupport(true, 2, true);
        JsonObject unknown = MachineEnvironmentReader.circuitRow("h-0002", throwing, inventory);
        assertFalse(
            unknown.get("supported")
                .getAsBoolean());
        assertTrue(
            unknown.get("circuit")
                .isJsonNull());
        assertEquals(
            "unknown",
            unknown.get("status")
                .getAsString());

        FakeCircuitSupport negativeSlot = new FakeCircuitSupport(true, -1, false);
        JsonObject badSlot = MachineEnvironmentReader.circuitRow("h-0003", negativeSlot, inventory);
        assertTrue(
            badSlot.get("supported")
                .getAsBoolean());
        assertTrue(
            badSlot.get("circuit")
                .isJsonNull());
        assertEquals(
            "unknown",
            badSlot.get("status")
                .getAsString());
    }

    @Test
    void cleanroomOkStatesUseGtThresholdAndPercentage() {
        JsonObject full = MachineEnvironmentReader.describeCleanroom(new StubCleanroom(true, 10000, false, false));
        assertCleanroom(full, "ok", true, 100.0);
        assertTrue(
            full.get("reason")
                .getAsString()
                .contains("100%"));

        JsonObject partial = MachineEnvironmentReader.describeCleanroom(new StubCleanroom(true, 7550, false, false));
        assertCleanroom(partial, "ok", true, 75.5);
        assertTrue(
            partial.get("reason")
                .getAsString()
                .contains("可能"));

        JsonObject tiny = MachineEnvironmentReader.describeCleanroom(new StubCleanroom(true, 1, false, false));
        assertCleanroom(tiny, "ok", true, 0.01);

        JsonObject clamped = MachineEnvironmentReader.describeCleanroom(new StubCleanroom(true, 12000, false, false));
        assertCleanroom(clamped, "ok", true, 100.0);
    }

    @Test
    void cleanroomFailureStatesDoNotPretendToBeUsable() {
        JsonObject missing = MachineEnvironmentReader.describeCleanroom(null);
        assertCleanroom(missing, "missing", false, null);

        JsonObject invalid = MachineEnvironmentReader.describeCleanroom(new StubCleanroom(false, 5000, false, false));
        assertCleanroom(invalid, "invalid", false, 50.0);

        JsonObject invalidUnreadable = MachineEnvironmentReader
            .describeCleanroom(new StubCleanroom(false, 0, false, true));
        assertCleanroom(invalidUnreadable, "invalid", false, null);

        JsonObject zero = MachineEnvironmentReader.describeCleanroom(new StubCleanroom(true, 0, false, false));
        assertCleanroom(zero, "zero", false, 0.0);
    }

    @Test
    void onlyExplicitFakeCleanroomIsBypassed() {
        JsonObject bypassed = MachineEnvironmentReader.describeCleanroom(FakeCleanroom.INSTANCE);
        assertCleanroom(bypassed, "bypassed", true, 100.0);
        assertTrue(
            bypassed.get("reason")
                .getAsString()
                .contains("豁免"));

        JsonObject realFull = MachineEnvironmentReader.describeCleanroom(new StubCleanroom(true, 10000, false, false));
        assertEquals(
            "ok",
            realFull.get("status")
                .getAsString());
    }

    @Test
    void unreadableCleanroomStateIsUnknownWithoutGuessing() {
        JsonObject invalidThrows = MachineEnvironmentReader.describeCleanroom(new StubCleanroom(true, 0, true, false));
        assertCleanroom(invalidThrows, "unknown", null, null);

        JsonObject cleannessThrows = MachineEnvironmentReader
            .describeCleanroom(new StubCleanroom(true, 0, false, true));
        assertCleanroom(cleannessThrows, "unknown", null, null);
        assertTrue(
            cleannessThrows.get("reason")
                .getAsString()
                .contains("损失"));

        assertCleanroom(MachineEnvironmentReader.unknownCleanroom("测试未知损失。"), "unknown", null, null);
        assertCleanroom(MachineEnvironmentReader.notApplicableCleanroom(), "not_applicable", null, null);
    }

    @Test
    void appendOmitsBothFieldsForNonGtTilesAndToleratesNull() {
        JsonObject json = new JsonObject();
        json.addProperty("marker", 1);

        MachineEnvironmentReader.append(json, new TileEntity() {});
        assertEquals(
            1,
            json.entrySet()
                .size());
        assertEquals(
            1,
            json.get("marker")
                .getAsInt());
        assertFalse(json.has("virtualCircuit"));
        assertFalse(json.has("cleanroom"));

        MachineEnvironmentReader.append(json, null);
        MachineEnvironmentReader.append(null, new TileEntity() {});
        assertEquals(
            1,
            json.entrySet()
                .size());
    }

    private static void assertCleanroom(JsonObject json, String status, Boolean requirementMet,
        Double cleannessPercent) {
        assertEquals(Set.of("status", "requirementMet", "cleannessPercent", "reason"), keys(json));
        assertEquals(
            status,
            json.get("status")
                .getAsString());
        if (requirementMet == null) {
            assertTrue(
                json.get("requirementMet")
                    .isJsonNull());
        } else {
            assertEquals(
                requirementMet,
                json.get("requirementMet")
                    .getAsBoolean());
        }
        if (cleannessPercent == null) {
            assertTrue(
                json.get("cleannessPercent")
                    .isJsonNull());
        } else {
            assertEquals(
                cleannessPercent,
                json.get("cleannessPercent")
                    .getAsDouble(),
                0.0001);
        }
        assertFalse(
            json.get("reason")
                .getAsString()
                .isEmpty());
    }

    private static Set<String> keys(JsonObject json) {
        return json.entrySet()
            .stream()
            .map(entry -> entry.getKey())
            .collect(Collectors.toSet());
    }

    private static ItemStack circuit(int number) {
        ItemStack stack = new ItemStack(new Item(), 1, 0);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("configuration", number);
        stack.setTagCompound(tag);
        return stack;
    }

    /** 假虚拟电路槽：可控制是否允许选择、槽位和读取异常。 */
    private static final class FakeCircuitSupport implements IConfigurationCircuitSupport {

        private final boolean allowed;
        private final int slot;
        private final boolean throwOnAllow;

        private FakeCircuitSupport(boolean allowed, int slot, boolean throwOnAllow) {
            this.allowed = allowed;
            this.slot = slot;
            this.throwOnAllow = throwOnAllow;
        }

        @Override
        public int getCircuitSlot() {
            return slot;
        }

        @Override
        public boolean allowSelectCircuit() {
            if (throwOnAllow) {
                throw new IllegalStateException("测试异常");
            }
            return allowed;
        }

        @Override
        public int getCircuitSlotX() {
            return 0;
        }

        @Override
        public int getCircuitSlotY() {
            return 0;
        }
    }

    /** 假超净间：可控制有效性、洁净度与读取异常。 */
    private static final class StubCleanroom implements ICleanroom {

        private final boolean valid;
        private final int cleanness;
        private final boolean throwOnValid;
        private final boolean throwOnCleanness;

        private StubCleanroom(boolean valid, int cleanness, boolean throwOnValid, boolean throwOnCleanness) {
            this.valid = valid;
            this.cleanness = cleanness;
            this.throwOnValid = throwOnValid;
            this.throwOnCleanness = throwOnCleanness;
        }

        @Override
        public int getCleanness() {
            if (throwOnCleanness) {
                throw new IllegalStateException("测试异常");
            }
            return cleanness;
        }

        @Override
        public boolean isValidCleanroom() {
            if (throwOnValid) {
                throw new IllegalStateException("测试异常");
            }
            return valid;
        }

        @Override
        public void pollute() {}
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

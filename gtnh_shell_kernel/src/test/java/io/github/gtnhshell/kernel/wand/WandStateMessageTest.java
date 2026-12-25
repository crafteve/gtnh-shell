package io.github.gtnhshell.kernel.wand;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import cpw.mods.fml.common.network.ByteBufUtils;
import io.github.gtnhshell.kernel.console.Binding;
import io.github.gtnhshell.kernel.console.BindingTable;
import io.github.gtnhshell.kernel.network.WandStateMessage;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

/** 绑定杖快照网络包的序列化测试：字段、可空列表、绑定顺序与数量上限。 */
class WandStateMessageTest {

    @Test
    void roundTripsAllFieldsAndBindings() {
        WandStateMessage original = new WandStateMessage(
            "console-a",
            true,
            -1,
            10,
            70,
            -20,
            7,
            List.of(new Binding("b-1", 0, 1, 64, 2), new Binding("b-2", -1, 3, 65, -4)));
        ByteBuf buffer = Unpooled.buffer();
        try {
            original.toBytes(buffer);
            WandStateMessage decoded = new WandStateMessage();
            decoded.fromBytes(buffer);

            assertEquals("console-a", decoded.consoleId());
            assertTrue(decoded.available());
            assertEquals(-1, decoded.dim());
            assertEquals(10, decoded.x());
            assertEquals(70, decoded.y());
            assertEquals(-20, decoded.z());
            assertEquals(7, decoded.revision());
            assertEquals(original.bindings(), decoded.bindings());
            assertEquals(0, buffer.readableBytes());
        } finally {
            buffer.release();
        }
    }

    @Test
    void roundTripsUnavailableSnapshot() {
        WandStateMessage original = new WandStateMessage("console-a", false, 0, 10, 70, 20, 0, List.of());
        ByteBuf buffer = Unpooled.buffer();
        try {
            original.toBytes(buffer);
            WandStateMessage decoded = new WandStateMessage();
            decoded.fromBytes(buffer);

            assertEquals("console-a", decoded.consoleId());
            assertFalse(decoded.available());
            assertEquals(0, decoded.revision());
            assertTrue(
                decoded.bindings()
                    .isEmpty());
            assertEquals(0, buffer.readableBytes());
        } finally {
            buffer.release();
        }
    }

    @Test
    void rejectsBindingCountAboveTableLimit() {
        ByteBuf buffer = Unpooled.buffer();
        try {
            ByteBufUtils.writeUTF8String(buffer, "console-a");
            buffer.writeBoolean(true);
            buffer.writeInt(0);
            buffer.writeInt(10);
            buffer.writeInt(70);
            buffer.writeInt(20);
            buffer.writeInt(0);
            buffer.writeInt(BindingTable.MAX_BINDINGS + 1);

            WandStateMessage decoded = new WandStateMessage();
            assertThrows(IllegalArgumentException.class, () -> decoded.fromBytes(buffer));
        } finally {
            buffer.release();
        }
    }
}

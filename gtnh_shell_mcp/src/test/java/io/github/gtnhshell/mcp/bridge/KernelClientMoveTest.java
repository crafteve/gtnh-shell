package io.github.gtnhshell.mcp.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;

import org.junit.jupiter.api.Test;

import io.github.gtnhshell.mcp.protocol.ToolExecutionException;

/** 桥只接受带 toColor 的搬运门面重载，旧内核必须被拒绝而不是回退旧签名。 */
class KernelClientMoveTest {

    /** 旧内核门面的形状：只有不带颜色的旧重载。 */
    public static final class LegacyBridge {

        /** 旧重载。 */
        public static String move(String console, String from, String to, String item, long count, String nbt,
            String fromSlot, String toSlot, String fromHatch, String toHatch, int steps) {
            return "legacy";
        }
    }

    /** 新内核门面的形状：新旧两个重载并存，必须选中带颜色的那个。 */
    public static final class ColorBridge {

        /** 旧重载，不应被桥选中。 */
        public static String move(String console, String from, String to, String item, long count, String nbt,
            String fromSlot, String toSlot, String fromHatch, String toHatch, int steps) {
            return "legacy";
        }

        /** 带 toColor 的新重载。 */
        public static String move(String console, String from, String to, String item, long count, String nbt,
            String fromSlot, String toSlot, String fromHatch, String toHatch, String toColor, int steps) {
            return "color:" + toColor + ":" + steps;
        }
    }

    @Test
    void legacyBridgeWithoutColorOverloadIsRefused() {
        ToolExecutionException error = assertThrows(
            ToolExecutionException.class,
            () -> KernelClient.findMove(LegacyBridge.class));
        assertEquals("bridge_mismatch", error.getCode());
        assertTrue(
            error.getMessage()
                .contains("toColor"));
    }

    @Test
    void newOverloadKeepsToColorBeforeSteps() throws Exception {
        Method method = KernelClient.findMove(ColorBridge.class);
        assertEquals(12, method.getParameterCount());
        assertEquals(String.class, method.getParameterTypes()[10]);
        assertEquals(int.class, method.getParameterTypes()[11]);
        assertEquals("color:red:20", method.invoke(null, "c", "from", "to", "item", 1L, "", "", "", "", "", "red", 20));
        assertEquals("color:null:5", method.invoke(null, "c", "from", "to", "item", 1L, "", "", "", "", "", null, 5));
    }
}

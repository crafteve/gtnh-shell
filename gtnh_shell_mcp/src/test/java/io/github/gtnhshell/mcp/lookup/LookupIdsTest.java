package io.github.gtnhshell.mcp.lookup;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** LookupIds 的纯逻辑测试：契约 id 拼装。 */
class LookupIdsTest {

    @Test
    void buildsItemId() {
        assertEquals("item:minecraft:iron_ingot:0", LookupIds.item("minecraft:iron_ingot", 0));
        assertEquals("item:minecraft:wool:14", LookupIds.item("minecraft:wool", 14));
    }

    @Test
    void buildsFluidId() {
        assertEquals("fluid:iron.molten", LookupIds.fluid("iron.molten"));
    }
}

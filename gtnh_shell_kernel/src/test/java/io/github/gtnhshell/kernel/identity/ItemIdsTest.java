package io.github.gtnhshell.kernel.identity;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** 契约 id 拼装：元数据为零也必须写。 */
class ItemIdsTest {

    @Test
    void buildsItemIdWithZeroMeta() {
        assertEquals("item:minecraft:iron_ingot:0", ItemIds.item("minecraft:iron_ingot", 0));
        assertEquals("item:gregtech:gt.metaitem.01:32750", ItemIds.item("gregtech:gt.metaitem.01", 32750));
    }

    @Test
    void buildsFluidId() {
        assertEquals("fluid:water", ItemIds.fluid("water"));
    }
}

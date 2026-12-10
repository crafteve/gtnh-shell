package io.github.gtnhshell.kernel.inventory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonObject;

/**
 * 库存投影的单测：盯住「两个通道字段名不能混」这条。
 *
 * <p>
 * 曾经的 bug 就是物品与流体共用一个方法，结果流体输出了 {@code slots} + {@code {slot, count}}，
 * 与文档里的 {@code tanks} + {@code {key, amount}} 对不上。
 */
class InventoryJsonTest {

    /** 一个带物品与流体的来源。 */
    private static InventorySource source() {
        InventoryEntry item = new InventoryEntry(
            "item:minecraft:iron_ingot:0",
            "铁锭",
            5,
            null,
            List.of(new InventoryEntry.Part("h-2ede:0", 5)));
        InventoryEntry fluid = new InventoryEntry(
            "fluid:nitrogen",
            "氮",
            1460,
            null,
            List.of(new InventoryEntry.Part("h-a105:t0", 1350), new InventoryEntry.Part("h-cabf:t0", 110)));
        return new InventorySource("b-1", "大化反", true, List.of(item), List.of(fluid));
    }

    @Test
    void itemUsesSlotsAndFluidUsesTanks() {
        JsonObject json = InventoryJson.detail("b-1", "all", source(), 0, 50);

        JsonObject item = json.getAsJsonArray("items")
            .get(0)
            .getAsJsonObject();
        assertEquals(
            5,
            item.get("count")
                .getAsInt());
        JsonObject slot = item.getAsJsonArray("slots")
            .get(0)
            .getAsJsonObject();
        assertEquals(
            "h-2ede:0",
            slot.get("key")
                .getAsString());
        assertEquals(
            5,
            slot.get("count")
                .getAsInt());

        JsonObject fluid = json.getAsJsonArray("fluids")
            .get(0)
            .getAsJsonObject();
        assertEquals(
            1460,
            fluid.get("amount")
                .getAsInt());
        JsonObject tank = fluid.getAsJsonArray("tanks")
            .get(0)
            .getAsJsonObject();
        assertEquals(
            "h-a105:t0",
            tank.get("key")
                .getAsString());
        assertEquals(
            1350,
            tank.get("amount")
                .getAsInt());
    }

    @Test
    void bigAmountsBecomeCompactText() {
        InventorySource big = new InventorySource(
            "ae",
            "ME 网络",
            true,
            List.of(),
            List.of(new InventoryEntry("fluid:nitrogen", "氮", 4503599627370495L, null, List.of())));

        JsonObject json = InventoryJson.detail("ae", "fluid", big, 0, 50);

        assertTrue(
            json.getAsJsonArray("fluids")
                .get(0)
                .getAsJsonObject()
                .get("amount")
                .isJsonPrimitive());
        assertEquals(
            "4.50P",
            json.getAsJsonArray("fluids")
                .get(0)
                .getAsJsonObject()
                .get("amount")
                .getAsString());
    }

    @Test
    void itemAndFluidPaginationAreReportedSeparately() {
        List<InventoryEntry> items = new ArrayList<>();
        for (int index = 0; index < 51; index++) {
            items.add(new InventoryEntry("item:test:item_" + index, "物品" + index, 1, null, List.of()));
        }
        InventorySource big = new InventorySource(
            "b-1",
            "箱子",
            true,
            items,
            List.of(new InventoryEntry("fluid:nitrogen", "氮", 1000, null, List.of())));

        JsonObject all = InventoryJson.detail("b-1", "all", big, 0, 50);
        assertTrue(
            all.get("itemsTruncated")
                .getAsBoolean());
        assertFalse(
            all.get("fluidsTruncated")
                .getAsBoolean());
        assertFalse(all.has("truncated"));

        JsonObject itemOnly = InventoryJson.detail("b-1", "item", big, 0, 50);
        assertTrue(itemOnly.has("itemsTruncated"));
        assertFalse(itemOnly.has("fluidsTruncated"));

        JsonObject fluidOnly = InventoryJson.detail("b-1", "fluid", big, 0, 50);
        assertFalse(fluidOnly.has("itemsTruncated"));
        assertTrue(fluidOnly.has("fluidsTruncated"));
    }

    @Test
    void directoryAndFindUseTheirOwnTruncatedNames() {
        InventorySource first = new InventorySource(
            "b-1",
            "箱子-1",
            true,
            List.of(new InventoryEntry("item:test:a", "甲", 1, null, List.of())),
            List.of());
        InventorySource second = new InventorySource(
            "b-2",
            "箱子-2",
            true,
            List.of(new InventoryEntry("item:test:b", "乙", 1, null, List.of())),
            List.of());
        List<InventorySource> sources = List.of(first, second);

        JsonObject directory = InventoryJson.directory("all", "all", sources, 0, 1, List.of());
        assertTrue(
            directory.get("sourcesTruncated")
                .getAsBoolean());
        assertFalse(directory.has("truncated"));

        JsonObject found = InventoryJson.find("测试", 2, sources, List.of("item:test:a", "item:test:b"), "all", 0, 1, 10);
        assertTrue(
            found.get("itemsTruncated")
                .getAsBoolean());
        assertFalse(found.has("truncated"));
    }
}

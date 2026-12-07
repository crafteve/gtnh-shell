package io.github.gtnhshell.kernel.inventory;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

/**
 * 库存结果的 JSON 投影：只做拼装，不做判断。
 *
 * <p>
 * 两种视图：
 * <ul>
 * <li>目录：只给每个来源的种类数与件数，用来回答「我有什么、在哪」。</li>
 * <li>明细：指定一个来源后给物品与流体内容，带分页。</li>
 * </ul>
 *
 * <p>
 * 条目按 id 字典序排，保证翻页时同一物品不会因为数量变化而跳页。
 */
public final class InventoryJson {

    /** 目录视图默认每页来源数。 */
    public static final int DIRECTORY_DEFAULT_LIMIT = 20;

    /** 明细视图默认每页条目数。 */
    public static final int DETAIL_DEFAULT_LIMIT = 50;

    /** 单页上限。 */
    public static final int MAX_LIMIT = 200;

    private InventoryJson() {}

    /**
     * 目录视图。
     *
     * @param target  目标参数原值
     * @param channel 通道
     * @param sources 全部来源
     * @param offset  偏移
     * @param limit   每页条数
     * @return JSON
     */
    public static JsonObject directory(String target, String channel, List<InventorySource> sources, int offset,
        int limit) {
        int pageLimit = clampLimit(limit, DIRECTORY_DEFAULT_LIMIT);
        int from = Math.min(offset, sources.size());
        int to = Math.min(from + pageLimit, sources.size());
        JsonObject root = new JsonObject();
        root.addProperty("target", target);
        root.addProperty("channel", channel);
        root.addProperty("offset", from);
        root.addProperty("limit", pageLimit);
        root.addProperty("total", sources.size());
        if (to < sources.size()) {
            root.addProperty("truncated", true);
            root.addProperty("nextOffset", to);
        } else {
            root.addProperty("truncated", false);
        }
        JsonArray array = new JsonArray();
        for (int index = from; index < to; index++) {
            InventorySource source = sources.get(index);
            JsonObject item = new JsonObject();
            item.addProperty("id", source.id());
            item.addProperty("name", source.name());
            if (!source.loaded()) {
                item.addProperty("loaded", false);
            }
            if (!"fluid".equals(channel)) {
                item.addProperty("itemsTotal", source.itemKinds());
                item.addProperty("itemsCount", source.itemCount());
            }
            if (!"item".equals(channel)) {
                item.addProperty("fluidsTotal", source.fluidKinds());
                item.addProperty("fluidsCount", source.fluidAmount());
            }
            array.add(item);
        }
        root.add("sources", array);
        root.add("warnings", new JsonArray());
        return root;
    }

    /**
     * 明细视图。
     *
     * @param target  目标参数原值
     * @param channel 通道
     * @param source  来源
     * @param offset  偏移
     * @param limit   每页条数
     * @return JSON
     */
    public static JsonObject detail(String target, String channel, InventorySource source, int offset, int limit) {
        int pageLimit = clampLimit(limit, DETAIL_DEFAULT_LIMIT);
        JsonObject root = new JsonObject();
        root.addProperty("target", target);
        root.addProperty("channel", channel);
        root.addProperty("offset", offset);
        root.addProperty("limit", pageLimit);
        JsonObject head = new JsonObject();
        head.addProperty("id", source.id());
        head.addProperty("name", source.name());
        head.addProperty("itemsTotal", source.itemKinds());
        head.addProperty("fluidsTotal", source.fluidKinds());
        head.addProperty("itemsCount", source.itemCount());
        head.addProperty("fluidsCount", source.fluidAmount());
        if (!source.loaded()) {
            head.addProperty("loaded", false);
        }
        root.add("source", head);
        boolean truncated = false;
        if (!"fluid".equals(channel)) {
            Page<InventoryEntry> page = page(source.items(), offset, pageLimit);
            JsonArray items = new JsonArray();
            for (InventoryEntry entry : page.entries) {
                items.add(entryJson(entry, "count"));
            }
            root.add("items", items);
            truncated |= page.truncated;
        }
        if (!"item".equals(channel)) {
            Page<InventoryEntry> page = page(source.fluids(), offset, pageLimit);
            JsonArray fluids = new JsonArray();
            for (InventoryEntry entry : page.entries) {
                fluids.add(entryJson(entry, "amount"));
            }
            root.add("fluids", fluids);
            truncated |= page.truncated;
        }
        root.addProperty("truncated", truncated);
        return root;
    }

    /** 一条物品或流体。 */
    private static JsonObject entryJson(InventoryEntry entry, String amountName) {
        JsonObject item = new JsonObject();
        item.addProperty("id", entry.id());
        item.addProperty("name", entry.name());
        item.addProperty(amountName, entry.count());
        if (entry.nbt() != null) {
            item.addProperty("nbt", entry.nbt());
        }
        if (!entry.slots()
            .isEmpty()) {
            JsonArray slots = new JsonArray();
            for (InventoryEntry.SlotAmount slot : entry.slots()) {
                JsonObject one = new JsonObject();
                one.addProperty("slot", slot.slot());
                one.addProperty("count", slot.count());
                slots.add(one);
            }
            item.add("slots", slots);
        }
        return item;
    }

    /** 排序后分页。 */
    private static Page<InventoryEntry> page(List<InventoryEntry> entries, int offset, int limit) {
        List<InventoryEntry> sorted = new ArrayList<>(entries);
        sorted.sort(Comparator.comparing(InventoryEntry::id));
        int from = Math.min(offset, sorted.size());
        int to = Math.min(from + limit, sorted.size());
        return new Page<>(sorted.subList(from, to), to < sorted.size());
    }

    /** 限幅。 */
    private static int clampLimit(int limit, int fallback) {
        int value = limit <= 0 ? fallback : limit;
        return Math.min(value, MAX_LIMIT);
    }

    /** 一页结果。 */
    private static final class Page<T> {

        private final List<T> entries;

        private final boolean truncated;

        private Page(List<T> entries, boolean truncated) {
            this.entries = entries;
            this.truncated = truncated;
        }
    }
}

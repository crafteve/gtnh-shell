package io.github.gtnhshell.kernel.inventory;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import io.github.gtnhshell.kernel.quantity.Quantity;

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
     * @param target   目标参数原值
     * @param channel  通道
     * @param sources  全部来源
     * @param offset   偏移
     * @param limit    每页条数
     * @param warnings 非致命提示
     * @return JSON
     */
    public static JsonObject directory(String target, String channel, List<InventorySource> sources, int offset,
        int limit, List<String> warnings) {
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
                item.addProperty("itemsKinds", distinctIds(source.items()));
                item.add("itemsCount", Quantity.json(source.itemCount()));
            }
            if (!"item".equals(channel)) {
                item.addProperty("fluidsTotal", source.fluidKinds());
                item.addProperty("fluidsKinds", distinctIds(source.fluids()));
                item.add("fluidsCount", Quantity.json(source.fluidAmount()));
            }
            array.add(item);
        }
        root.add("sources", array);
        JsonArray warningArray = new JsonArray();
        if (warnings != null) {
            for (String warning : warnings) {
                warningArray.add(new com.google.gson.JsonPrimitive(warning));
            }
        }
        root.add("warnings", warningArray);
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
        if (!"fluid".equals(channel)) {
            head.addProperty("itemsTotal", source.itemKinds());
            head.addProperty("itemsKinds", distinctIds(source.items()));
            head.add("itemsCount", Quantity.json(source.itemCount()));
        }
        if (!"item".equals(channel)) {
            head.addProperty("fluidsTotal", source.fluidKinds());
            head.addProperty("fluidsKinds", distinctIds(source.fluids()));
            head.add("fluidsCount", Quantity.json(source.fluidAmount()));
        }
        if (!source.loaded()) {
            head.addProperty("loaded", false);
        }
        root.add("source", head);
        boolean truncated = false;
        if (!"fluid".equals(channel)) {
            Page<InventoryEntry> page = page(source.items(), offset, pageLimit);
            JsonArray items = new JsonArray();
            for (InventoryEntry entry : page.entries) {
                items.add(entryJson(entry, true));
            }
            root.add("items", items);
            truncated |= page.truncated;
        }
        if (!"item".equals(channel)) {
            Page<InventoryEntry> page = page(source.fluids(), offset, pageLimit);
            JsonArray fluids = new JsonArray();
            for (InventoryEntry entry : page.entries) {
                fluids.add(entryJson(entry, false));
            }
            root.add("fluids", fluids);
            truncated |= page.truncated;
        }
        root.addProperty("truncated", truncated);
        return root;
    }

    /**
     * 一条物品或流体。
     *
     * <p>
     * 两个通道的字段名按语义分开：物品是 {@code count} + {@code slots}，流体是 {@code amount} +
     * {@code tanks}；位置明细里的键统一叫 {@code key}，因为它就是位置键，不是槽号。
     *
     * @param entry 条目
     * @param item  物品为 true，流体为 false
     * @return JSON
     */
    private static JsonObject entryJson(InventoryEntry entry, boolean item) {
        JsonObject json = new JsonObject();
        json.addProperty("id", entry.id());
        json.addProperty("name", entry.name());
        json.add(item ? "count" : "amount", Quantity.json(entry.amount()));
        if (entry.nbt() != null) {
            json.addProperty("nbt", entry.nbt());
        }
        addParts(json, entry.parts(), item);
        return json;
    }

    /**
     * 位置明细。
     *
     * @param target 目标对象
     * @param parts  位置明细
     * @param item   物品为 true（slots + count），流体为 false（tanks + amount）
     */
    private static void addParts(JsonObject target, List<InventoryEntry.Part> parts, boolean item) {
        if (parts.isEmpty()) {
            return;
        }
        String arrayName = item ? "slots" : "tanks";
        String amountName = item ? "count" : "amount";
        JsonArray array = new JsonArray();
        for (InventoryEntry.Part part : parts) {
            JsonObject one = new JsonObject();
            one.addProperty("key", part.key());
            one.add(amountName, Quantity.json(part.amount()));
            array.add(one);
        }
        target.add(arrayName, array);
    }

    /** 按契约去重数种类，NBT 变体只算一种。 */
    private static int distinctIds(List<InventoryEntry> entries) {
        Set<String> ids = new HashSet<>();
        for (InventoryEntry entry : entries) {
            ids.add(entry.id());
        }
        return ids.size();
    }

    /** 排序后分页。 */
    private static Page<InventoryEntry> page(List<InventoryEntry> entries, int offset, int limit) {
        List<InventoryEntry> sorted = new ArrayList<>(entries);
        sorted.sort(Comparator.comparing(InventoryEntry::id));
        int from = Math.min(offset, sorted.size());
        int to = Math.min(from + limit, sorted.size());
        return new Page<>(sorted.subList(from, to), to < sorted.size());
    }

    /**
     * 查找视图：给定一批 id，汇总它们在各来源里的数量。
     *
     * @param query       原始查询词，原样回显
     * @param matched     NEI 里匹配到的 id 数，由桥算出
     * @param sources     全部来源
     * @param ids         目标 id 清单
     * @param channel     通道
     * @param offset      条目偏移
     * @param limit       每页条目数
     * @param sourceLimit 每个物品最多列几个来源
     * @return JSON
     */
    public static JsonObject find(String query, int matched, List<InventorySource> sources, List<String> ids,
        String channel, int offset, int limit, int sourceLimit) {
        int pageLimit = Math.min(limit <= 0 ? 20 : limit, 50);
        int perItem = Math.min(sourceLimit <= 0 ? 10 : sourceLimit, 50);
        Set<String> wanted = new HashSet<>(ids);
        Map<String, Found> found = new LinkedHashMap<>();
        for (InventorySource source : sources) {
            if (!source.loaded()) {
                continue;
            }
            if (!"fluid".equals(channel)) {
                collect(source, source.items(), wanted, found);
            }
            if (!"item".equals(channel)) {
                collect(source, source.fluids(), wanted, found);
            }
        }
        List<Found> ordered = new ArrayList<>(found.values());
        ordered.sort((left, right) -> Long.compare(right.total, left.total));
        Set<String> distinct = new HashSet<>();
        for (Found one : ordered) {
            distinct.add(one.id);
        }
        int distinctIds = distinct.size();
        int from = Math.min(offset, ordered.size());
        int to = Math.min(from + pageLimit, ordered.size());
        JsonObject root = new JsonObject();
        root.addProperty("query", query);
        root.addProperty("matched", matched);
        root.addProperty("found", distinctIds);
        root.addProperty("returned", to - from);
        root.addProperty("offset", from);
        root.addProperty("truncated", to < ordered.size());
        JsonArray items = new JsonArray();
        for (int index = from; index < to; index++) {
            Found one = ordered.get(index);
            JsonObject item = new JsonObject();
            item.addProperty("id", one.id);
            item.addProperty("name", one.name);
            item.add("total", Quantity.json(one.total));
            if (one.nbt != null) {
                item.addProperty("nbt", one.nbt);
            }
            item.addProperty("sourceKinds", one.places.size());
            JsonArray places = new JsonArray();
            int listed = 0;
            for (Place place : one.places) {
                if (listed++ >= perItem) {
                    break;
                }
                boolean asItem = !one.id.startsWith("fluid:");
                JsonObject entry = new JsonObject();
                entry.addProperty("id", place.sourceId);
                entry.addProperty("name", place.sourceName);
                entry.add(asItem ? "count" : "amount", Quantity.json(place.amount));
                addParts(entry, place.parts, asItem);
                places.add(entry);
            }
            item.add("sources", places);
            items.add(item);
        }
        root.add("items", items);
        return root;
    }

    /** 把一个来源里命中的条目累加进去。 */
    private static void collect(InventorySource source, List<InventoryEntry> entries, Set<String> wanted,
        Map<String, Found> found) {
        for (InventoryEntry entry : entries) {
            if (!wanted.contains(entry.id())) {
                continue;
            }
            String key = entry.id() + "|" + (entry.nbt() == null ? "" : entry.nbt());
            Found one = found.get(key);
            if (one == null) {
                one = new Found(entry.id(), entry.name(), entry.nbt());
                found.put(key, one);
            }
            one.total += entry.amount();
            one.addPlace(source.id(), source.name(), entry.amount(), entry.parts());
        }
    }

    /** 一个被找到的物品（同 id 同 NBT）。 */
    private static final class Found {

        private final String id;

        private final String name;

        private final String nbt;

        private final List<Place> places = new ArrayList<>();

        private long total;

        private Found(String id, String name, String nbt) {
            this.id = id;
            this.name = name;
            this.nbt = nbt;
        }

        private void addPlace(String sourceId, String sourceName, long amount, List<InventoryEntry.Part> parts) {
            for (Place place : places) {
                if (place.sourceId.equals(sourceId)) {
                    place.amount += amount;
                    place.parts.addAll(parts);
                    return;
                }
            }
            Place place = new Place(sourceId, sourceName);
            place.amount = amount;
            place.parts.addAll(parts);
            places.add(place);
        }
    }

    /** 一个来源里的数量。 */
    private static final class Place {

        private final String sourceId;

        private final String sourceName;

        private final List<InventoryEntry.Part> parts = new ArrayList<>();

        private long amount;

        private Place(String sourceId, String sourceName) {
            this.sourceId = sourceId;
            this.sourceName = sourceName;
        }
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

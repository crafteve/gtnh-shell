package io.github.gtnhshell.kernel.identity;

import java.util.List;

import com.google.gson.JsonArray;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

/**
 * 把机器身份字段投影进 JSON，供绑定列表与探针共用。
 *
 * <p>
 * 两边必须说同一套字段名和取值，所以只在这里写一份。读不到的可选项写 null，
 * 原始仓级列表永远存在（单方块为空数组），不让调用方猜字段是不是漏了。
 */
public final class MachineJson {

    /** 缺身份时的纯占位，不拉游戏类进来。 */
    private static final BlockIdentity PLACEHOLDER = new BlockIdentity(
        "",
        0,
        "",
        "",
        "unknown",
        "none",
        "unknown",
        false,
        null,
        null,
        List.of());

    private MachineJson() {}

    /**
     * 往一个对象里追加身份字段。
     *
     * @param json     目标 JSON 对象
     * @param identity 方块身份；为 null 时按占位身份写
     */
    public static void put(JsonObject json, BlockIdentity identity) {
        BlockIdentity value = identity == null ? PLACEHOLDER : identity;
        json.addProperty("displayName", text(value.displayName()));
        json.addProperty("machineType", value.machineType() == null ? MachineTypes.UNKNOWN : value.machineType());
        json.addProperty("multiblock", value.multiblock());
        addNullable(json, "mode", value.mode());
        addNullable(json, "recipeMap", value.recipeMap());
        json.addProperty("tier", value.tier() == null ? "unknown" : value.tier());
        JsonArray hatchTiers = new JsonArray();
        if (value.energyHatchTiers() != null) {
            for (String tier : value.energyHatchTiers()) {
                hatchTiers.add(new JsonPrimitive(tier == null ? "unknown" : tier));
            }
        }
        json.add("energyHatchTiers", hatchTiers);
    }

    /** 可选项：有值写字符串，没有写 JSON null。 */
    private static void addNullable(JsonObject json, String name, String value) {
        if (value == null) {
            json.add(name, JsonNull.INSTANCE);
        } else {
            json.addProperty(name, value);
        }
    }

    /** 空文本统一成 unknown。 */
    private static String text(String value) {
        return value == null || value.isEmpty() ? "unknown" : value;
    }
}

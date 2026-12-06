package io.github.gtnhshell.kernel.bridge;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;

/**
 * 桥层的最小 JSON 编码：只负责把错误码与版本号拼成文本。
 *
 * <p>
 * 与探针的编码分开：桥的错误可能在游戏类还没加载时就产生，编码不能依赖游戏类。
 */
public final class BridgeCodec {

    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping()
        .create();

    private BridgeCodec() {}

    /**
     * 拼一个错误结果。
     *
     * @param code 错误码
     * @return JSON 文本
     */
    public static String error(String code) {
        JsonObject root = new JsonObject();
        root.addProperty("v", KernelBridge.BRIDGE_VERSION);
        root.addProperty("code", code);
        return GSON.toJson(root);
    }

    /**
     * 把探针结果编码成文本。
     *
     * @param root 结果对象
     * @return JSON 文本
     */
    public static String encode(JsonObject root) {
        root.addProperty("v", KernelBridge.BRIDGE_VERSION);
        return GSON.toJson(root);
    }
}

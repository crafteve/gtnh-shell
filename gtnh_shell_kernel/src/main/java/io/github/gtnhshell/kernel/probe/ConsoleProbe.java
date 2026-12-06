package io.github.gtnhshell.kernel.probe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import io.github.gtnhshell.kernel.bridge.BridgeCodec;
import io.github.gtnhshell.kernel.console.Binding;
import io.github.gtnhshell.kernel.console.ConsoleRegistry;
import io.github.gtnhshell.kernel.console.TileConsole;

/**
 * 控制台绑定表查询：调用方给出控制台 ID，按 ID 直取那一个控制台。
 *
 * <p>
 * 控制台是执行上下文，由调用方指定；服务端不做「扫世界找控制台」这种事，查找是 O(1)。
 */
public final class ConsoleProbe {

    private ConsoleProbe() {}

    /**
     * 读一个控制台的绑定表。
     *
     * @param consoleId 控制台身份令牌
     * @return JSON 文本
     */
    public static String listBindings(String consoleId) {
        if (consoleId == null || consoleId.isEmpty()) {
            return BridgeCodec.error("bad_argument");
        }
        TileConsole console = ConsoleRegistry.find(consoleId);
        if (console == null) {
            return BridgeCodec.error("console_not_loaded");
        }
        JsonArray bindings = new JsonArray();
        for (Binding binding : console.bindings()) {
            JsonObject item = new JsonObject();
            item.addProperty("name", binding.name());
            item.addProperty("x", binding.x());
            item.addProperty("y", binding.y());
            item.addProperty("z", binding.z());
            bindings.add(item);
        }
        JsonObject root = new JsonObject();
        root.addProperty("console", consoleId);
        root.addProperty("revision", console.revision());
        root.add("bindings", bindings);
        return BridgeCodec.encode(root);
    }
}

package io.github.gtnhshell.kernel.console;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 控制台索引：令牌到那一个方块实体的映射。
 *
 * <p>
 * 调用方带着令牌来，这里 O(1) 找到实例；绝不遍历世界、绝不扫维度。
 * 索引由方块实体自己的 {@code validate()} 与 {@code invalidate()} 维护，区块卸载即自动出表。
 */
public final class ConsoleRegistry {

    private static final Map<String, TileConsole> BY_ID = new ConcurrentHashMap<>();

    private ConsoleRegistry() {}

    /**
     * 登记一个已加载的控制台。
     *
     * @param console 控制台
     */
    public static void register(TileConsole console) {
        String id = console.consoleId();
        if (!id.isEmpty()) {
            BY_ID.put(id, console);
        }
    }

    /**
     * 注销一个卸载的控制台。
     *
     * @param console 控制台
     */
    public static void unregister(TileConsole console) {
        String id = console.consoleId();
        if (!id.isEmpty()) {
            BY_ID.remove(id, console);
        }
    }

    /**
     * 按令牌找控制台。
     *
     * @param consoleId 令牌
     * @return 控制台；没加载或不存在时为 null
     */
    public static TileConsole find(String consoleId) {
        return consoleId == null || consoleId.isEmpty() ? null : BY_ID.get(consoleId);
    }
}

package io.github.gtnhshell.kernel.console;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 控制台索引：ID 到已加载控制台的映射。
 *
 * <p>
 * 控制台自己有稳定 ID（存 NBT，跟着方块走），调用方用这个 ID 指定「用哪个控制台执行」。
 * 索引靠方块实体自己的 {@code validate()} / {@code invalidate()} 维护，查找是 O(1)，不遍历世界。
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
        BY_ID.put(console.consoleId(), console);
    }

    /**
     * 注销一个卸载的控制台。
     *
     * @param console 控制台
     */
    public static void unregister(TileConsole console) {
        BY_ID.remove(console.consoleId());
    }

    /**
     * 按 ID 找控制台。
     *
     * @param consoleId 控制台 ID
     * @return 控制台；没加载或不存在时为 null
     */
    public static TileConsole find(String consoleId) {
        return consoleId == null ? null : BY_ID.get(consoleId);
    }
}

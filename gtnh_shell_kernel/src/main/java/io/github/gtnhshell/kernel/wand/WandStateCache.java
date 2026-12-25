package io.github.gtnhshell.kernel.wand;

/**
 * 客户端保存的最近一份绑定杖快照。
 *
 * <p>
 * 只存服务端发来的最新结果，不碰世界也不访问服务端数据。提示与高亮每次按杖上配对信息核对令牌、
 * 维度和坐标，换了配对的杖或旧回包对不上时不会被误用。退出服务器时清空。
 */
public final class WandStateCache {

    /** 最近一份快照；尚未收到时为 null。 */
    private static volatile WandState current;

    private WandStateCache() {}

    /**
     * 收下一份服务端快照。
     *
     * @param state 新快照；null 忽略
     */
    public static void accept(WandState state) {
        if (state != null) {
            current = state;
        }
    }

    /**
     * 取与这把杖配对信息一致的快照。
     *
     * @param consoleId 杖上保存的控制台令牌
     * @param dim       杖上保存的控制台维度 id
     * @param x         杖上保存的控制台坐标 x
     * @param y         杖上保存的控制台坐标 y
     * @param z         杖上保存的控制台坐标 z
     * @return 一致的快照；还没收到或对不上时为 null
     */
    public static WandState find(String consoleId, int dim, int x, int y, int z) {
        WandState state = current;
        return state != null && state.matches(consoleId, dim, x, y, z) ? state : null;
    }

    /** 清空缓存，避免退出服务器后沿用上一局的数据。 */
    public static void clear() {
        current = null;
    }
}

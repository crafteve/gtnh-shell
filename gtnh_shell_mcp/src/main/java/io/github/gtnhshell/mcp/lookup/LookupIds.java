package io.github.gtnhshell.mcp.lookup;

/**
 * 契约 id 的拼装：物品 item:&lt;registryName&gt;[:&lt;meta&gt;]，流体 fluid:&lt;名称&gt;。
 *
 * <p>
 * 纯逻辑，不引用游戏类，可在 JUnit 里直接测。
 * </p>
 */
public final class LookupIds {

    /** 工具类不实例化。 */
    private LookupIds() {}

    /**
     * 拼物品 id。
     *
     * @param registryName 注册名。
     * @param meta         损坏值。
     * @return 契约 id。
     */
    public static String item(String registryName, int meta) {
        return "item:" + registryName + ":" + meta;
    }

    /**
     * 拼流体 id。
     *
     * @param name 流体注册名。
     * @return 契约 id。
     */
    public static String fluid(String name) {
        return "fluid:" + name;
    }
}

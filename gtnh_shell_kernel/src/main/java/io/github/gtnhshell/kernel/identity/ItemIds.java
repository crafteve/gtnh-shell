package io.github.gtnhshell.kernel.identity;

/**
 * 契约 id 的拼装：物品 {@code item:<注册名>:<meta>}，流体 {@code fluid:<注册名>}。
 *
 * <p>
 * 与桥的 {@code LookupIds} 同形但各写一份——两家不互相引用源码，只按 docs/spec 对齐。
 * meta 为 0 也必须写出来：省略 meta 会让 {@code item:a:0} 与 {@code item:a} 两种写法并存，
 * 调用方得猜。
 *
 * <p>
 * 纯逻辑，不引用游戏类，可在 JUnit 里直接测。
 */
public final class ItemIds {

    private ItemIds() {}

    /**
     * 拼物品 id。
     *
     * @param registryName 注册名，如 minecraft:iron_ingot
     * @param meta         元数据
     * @return 契约 id
     */
    public static String item(String registryName, int meta) {
        return "item:" + registryName + ":" + meta;
    }

    /**
     * 拼流体 id。
     *
     * @param name 流体注册名，如 water
     * @return 契约 id
     */
    public static String fluid(String name) {
        return "fluid:" + name;
    }
}

package io.github.gtnhshell.kernel.console;

/**
 * 带显示名字的绑定，供输出与同步使用。
 *
 * <p>
 * 名字与翻译键都是当次现算的，不要缓存它们——机器换了等级，缓存的旧名字就会骗人。
 *
 * @param id      绑定 id，寻址用
 * @param name    现算的显示名，如 基础卷板机-2-LV
 * @param nameKey 显示名对应的翻译键，客户端可据此翻成自己的语言
 * @param dim     维度 id
 * @param x       方块坐标
 * @param y       方块坐标
 * @param z       方块坐标
 */
public record NamedBinding(String id, String name, String nameKey, int dim, int x, int y, int z) {}

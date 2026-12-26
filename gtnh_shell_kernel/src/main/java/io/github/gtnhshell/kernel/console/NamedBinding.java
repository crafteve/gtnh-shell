package io.github.gtnhshell.kernel.console;

import io.github.gtnhshell.kernel.identity.BlockIdentity;
import io.github.gtnhshell.kernel.identity.IdentityReader;

/**
 * 带显示名字的绑定，供输出与同步使用。
 *
 * <p>
 * 名字与身份都是当次现算的，不要缓存它们——机器换了等级、配方表或模式，缓存的旧名字就会骗人。
 * 名字按当前配方表生成，不再靠旧显示名翻译键重翻，所以这里把完整身份一并带上给输出层。
 *
 * @param id       绑定 id，寻址用
 * @param name     现算的显示名，如 卷板机-1-HV 或 多方块-卷板机-1-EV
 * @param identity 目标方块的完整当前身份
 * @param dim      维度 id
 * @param x        方块坐标
 * @param y        方块坐标
 * @param z        方块坐标
 */
public record NamedBinding(String id, String name, BlockIdentity identity, int dim, int x, int y, int z) {

    /** 空身份用占位补上，保证输出层拿到的永远不是 null。 */
    public NamedBinding {
        identity = identity == null ? IdentityReader.unknown() : identity;
    }

    /**
     * 原始显示名的翻译键，仅供仍需要旧字段的调用方读取。
     *
     * <p>
     * 新名字不按这个键重翻，否则会把按配方表算出的名字改回旧机器名。
     *
     * @return 原始显示名翻译键
     */
    public String nameKey() {
        return identity.nameKey();
    }

    /**
     * 原始 GT 本地化显示名。
     *
     * @return 显示名
     */
    public String displayName() {
        return identity.displayName();
    }
}

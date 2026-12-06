package io.github.gtnhshell.kernel.identity;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 把一串身份编成名字。
 *
 * <p>
 * 名字不存盘，每次要的时候现算，所以这里的输入永远是「当前这一批方块的真实身份」。
 * 同一台机器升级后等级变了，名字跟着变；机器被拆走，名字自然从列表里消失。
 *
 * <p>
 * 编号规则：同名同等级的一个接一个编号，形如 基础卷板机-2-LV；没有等级的方块只给
 * 名字与编号，形如 箱子-1。编号保证同一次计算内唯一，是给人看的标签，不是寻址依据——
 * 寻址一律用绑定 id。
 */
public final class NameBuilder {

    /** 认不出名字时的占位基名。 */
    private static final String UNKNOWN_BASE = "unknown";

    private NameBuilder() {}

    /**
     * 按传入顺序编排名字。
     *
     * @param identities 身份列表，可为 null 元素（表示方块已不在）
     * @return 与输入等长的名字列表
     */
    public static List<String> assign(List<BlockIdentity> identities) {
        List<String> names = new ArrayList<>(identities.size());
        Map<String, Integer> counters = new HashMap<>();
        for (BlockIdentity identity : identities) {
            String displayName = displayNameOf(identity);
            String tier = identity == null ? "none" : identity.tier();
            int serial = counters.merge(displayName + "|" + tier, 1, Integer::sum);
            names.add(compose(displayName, serial, tier));
        }
        return names;
    }

    /** 拼一个名字：有等级时 名字-序号-等级，没有等级时 名字-序号。 */
    private static String compose(String displayName, int serial, String tier) {
        if (tier == null || tier.isEmpty() || "none".equals(tier)) {
            return displayName + "-" + serial;
        }
        return displayName + "-" + serial + "-" + tier;
    }

    /** 取基名，空则用占位。 */
    private static String displayNameOf(BlockIdentity identity) {
        if (identity == null || identity.displayName() == null
            || identity.displayName()
                .isEmpty()) {
            return UNKNOWN_BASE;
        }
        return identity.displayName();
    }
}

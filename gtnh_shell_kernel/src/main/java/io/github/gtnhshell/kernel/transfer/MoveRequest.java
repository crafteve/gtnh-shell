package io.github.gtnhshell.kernel.transfer;

/**
 * 一次搬运请求，参数校验之后的形态。
 *
 * <p>
 * 纯数据：没有物品实例、没有方块，规划层可以直接用它算账。{@code maxStack} 是物品自身最大叠数
 * （工具、剑是 1），由参数解析层从注册表里查好填进来，避免规划层再碰游戏对象。
 *
 * @param itemId     契约 id，item:&lt;注册名&gt;:&lt;meta&gt; 或 fluid:&lt;名&gt;
 * @param fluid      是流体还是物品，由 itemId 前缀决定
 * @param count      愿望数量；流体按 mB 计
 * @param nbt        NBT token；null 表示不限 NBT
 * @param fromId     来源 id
 * @param toId       目标 id
 * @param fromKey    来源位置键，可不给
 * @param toKey      目标位置键，可不给
 * @param stepsLimit 结果里最多返回几条清单
 * @param maxStack   物品自身最大叠数；流体填 64，不参与计算
 * @param toColor    目标仓颜色；null 表示按默认规则只投未染色仓，显式仓槽例外
 */
public record MoveRequest(String itemId, boolean fluid, long count, String nbt, String fromId, String toId,
    String fromKey, String toKey, int stepsLimit, int maxStack, String toColor) {

    /**
     * 旧调用方的构造入口：不带染色条件，委托给默认只投未染色仓的新规则。
     *
     * @param itemId     契约 id
     * @param fluid      是流体还是物品
     * @param count      愿望数量
     * @param nbt        NBT token
     * @param fromId     来源 id
     * @param toId       目标 id
     * @param fromKey    来源位置键
     * @param toKey      目标位置键
     * @param stepsLimit 清单条数上限
     * @param maxStack   物品自身最大叠数
     */
    public MoveRequest(String itemId, boolean fluid, long count, String nbt, String fromId, String toId, String fromKey,
        String toKey, int stepsLimit, int maxStack) {
        this(itemId, fluid, count, nbt, fromId, toId, fromKey, toKey, stepsLimit, maxStack, null);
    }
}

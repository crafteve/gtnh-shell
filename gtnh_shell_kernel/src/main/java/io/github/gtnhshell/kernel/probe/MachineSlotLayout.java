package io.github.gtnhshell.kernel.probe;

import java.util.Arrays;

/**
 * 槽位布局到角色表的纯函数。
 *
 * <p>
 * 不碰任何游戏类：输入四个起点与两个数量，输出每个槽的角色。这样单元测试不用进游戏。
 */
public final class MachineSlotLayout {

    private MachineSlotLayout() {}

    /**
     * 计算角色表。
     *
     * <p>
     * 判定顺序有讲究：先认电路与特殊槽，再认输入与输出。基础机器里这些区间互不重叠，但先认配置类能保证
     * 将来区间重叠时不会把配置槽误判成输入槽。
     *
     * @param size        槽位总数
     * @param inputStart  输入起点
     * @param inputCount  输入槽数
     * @param outputStart 输出起点
     * @param outputCount 输出槽数
     * @param circuitSlot 电路槽下标，负数表示没有
     * @param specialSlot 特殊槽下标，负数表示没有
     * @return 与槽位等长的角色表
     */
    public static SlotRole[] rolesOf(int size, int inputStart, int inputCount, int outputStart, int outputCount,
        int circuitSlot, int specialSlot) {
        SlotRole[] roles = new SlotRole[Math.max(0, size)];
        Arrays.fill(roles, SlotRole.UNKNOWN);
        assign(roles, circuitSlot, 1, SlotRole.CIRCUIT);
        assign(roles, specialSlot, 1, SlotRole.SPECIAL);
        assign(roles, inputStart, inputCount, SlotRole.INPUT);
        assign(roles, outputStart, outputCount, SlotRole.OUTPUT);
        return roles;
    }

    /** 把一段区间刷成指定角色，越界部分忽略。 */
    private static void assign(SlotRole[] roles, int start, int count, SlotRole role) {
        if (start < 0 || count <= 0) {
            return;
        }
        for (int i = start; i < start + count && i < roles.length; i++) {
            roles[i] = role;
        }
    }
}

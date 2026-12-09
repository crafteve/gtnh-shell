package io.github.gtnhshell.kernel.transfer;

import io.github.gtnhshell.kernel.probe.MachinePhase;

/**
 * 值守收产物的判定核心：给定本步读完的现场，决定下一步做什么，以及空闲计数的新值。
 *
 * <p>
 * 纯函数，不 import 任何游戏类型，也不持有状态：所有计数由调用方传入、由返回值带回。
 * 这样「同一 tick 调两次不会把空闲计数烧完」「输出没搬空就不判机器」这类规则可以直接单测。
 *
 * <p>
 * 判定顺序是本类的核心不变量：先判轮次上限——到了就收手，不再搬；然后看输出，输出没空就去搬
 * （不累计空闲）；输出空了才判 expect 零命中、读机器状态、累计空闲。顺序反了要么让轮次上限失效，
 * 要么把「输出满导致停」误判成故障。
 *
 * <p>
 * 没有时间上限：一轮是「成功搬运一笔」，机器产出再快也一定会增长，所以 {@code maxRounds}
 * 在任何产出速度下都可靠。真正收场靠机器停住、收满轮次或人工取消。
 */
public final class CollectPlanner {

    /** 等机器加工时最多睡多少个 tick，兜住进度读数不准或配方被外部改动。 */
    public static final int WAIT_MAX_TICKS = 200;

    private CollectPlanner() {}

    /**
     * 本步读完之后的现场。
     *
     * <p>
     * 输出非空时 {@code phase}/{@code check}/{@code progress*} 根本没有读，传 null 与 0：
     * 判定在轮次上限那一步就能返回，或者直接去搬，不会用它们。
     *
     * @param outputEmpty   输出侧是否已经搬空
     * @param phase         机器阶段，可为 null
     * @param check         配方检查结果 id，可为 null
     * @param progressNow   当前进度
     * @param progressTotal 总进度
     * @param rounds        已收轮次，由调用方在每次成功搬运后累加
     * @param idleTicks     已累计的空闲 tick 数
     * @param idleTickStamp 上次累计空闲时的世界 tick
     * @param expectHit     expect 命中笔数
     * @param expectMiss    expect 未命中笔数
     * @param expectActive  是否配置了 expect 名单
     * @param nowTick       当前世界 tick
     */
    public record View(boolean outputEmpty, String phase, String check, int progressNow, int progressTotal, int rounds,
        int idleTicks, long idleTickStamp, int expectHit, int expectMiss, boolean expectActive, long nowTick) {}

    /**
     * 一步的判定结果。
     *
     * @param action        下一步做什么
     * @param idleTicks     结算后的空闲计数
     * @param idleTickStamp 结算后的空闲累计 tick
     * @param nextProbeTick 下次允许推进的 tick；0 表示不限
     * @param reason        结束原因；非结束时为 null
     */
    public record Decision(Action action, int idleTicks, long idleTickStamp, long nextProbeTick, String reason) {}

    /** 下一步的动作。 */
    public enum Action {

        /** 输出侧有内容，去搬一笔。 */
        COLLECT,

        /** 本 tick 到此为止，下个 tick 再来。 */
        WAIT,

        /** 正常结束。 */
        END_DONE,

        /** 失败结束。 */
        END_FAILED
    }

    /**
     * 判定下一步。
     *
     * @param view   本步现场
     * @param limits 限额
     * @return 判定结果
     */
    public static Decision decide(View view, CollectLimits limits) {
        if (limits.maxRounds() > 0 && view.rounds() >= limits.maxRounds()) {
            // 收满了：立刻收手，不再搬当前输出。
            return end(Action.END_DONE, CollectReason.MAX_ROUNDS, view);
        }
        if (!view.outputEmpty()) {
            // 有东西就搬：不判机器、不累计空闲（输出还在说明机器没停）。
            return new Decision(Action.COLLECT, 0, view.nowTick(), 0L, null);
        }
        if (view.expectActive() && view.expectHit() == 0 && view.expectMiss() > 0) {
            return end(Action.END_FAILED, CollectReason.UNEXPECTED_OUTPUT, view);
        }
        if (MachinePhase.RUNNING.equals(view.phase())) {
            return new Decision(
                Action.WAIT,
                0,
                view.nowTick(),
                view.nowTick() + waitTicks(view.progressNow(), view.progressTotal()),
                null);
        }
        int idleTicks = view.idleTicks();
        long idleTickStamp = view.idleTickStamp();
        if (view.nowTick() != idleTickStamp) {
            // 同一个 tick 里可能被叫多次（队列按预算轮转），计数只认世界 tick，避免一 tick 烧完二十次。
            idleTicks++;
            idleTickStamp = view.nowTick();
        }
        if (idleTicks >= limits.idleTicks()) {
            return new Decision(Action.END_DONE, idleTicks, idleTickStamp, 0L, CollectReason.ofCheck(view.check()));
        }
        return new Decision(Action.WAIT, idleTicks, idleTickStamp, view.nowTick() + 1, null);
    }

    /**
     * 剩余进度折算成等几个 tick。
     *
     * @param progressNow   当前进度
     * @param progressTotal 总进度
     * @return 一到 {@link #WAIT_MAX_TICKS} 之间的 tick 数
     */
    public static long waitTicks(int progressNow, int progressTotal) {
        int remaining = progressTotal - progressNow;
        if (remaining <= 0) {
            return 1L;
        }
        return Math.min(WAIT_MAX_TICKS, remaining);
    }

    /** 结束判定：空闲计数原样带回，不再推进。 */
    private static Decision end(Action action, String reason, View view) {
        return new Decision(action, view.idleTicks(), view.idleTickStamp(), 0L, reason);
    }
}

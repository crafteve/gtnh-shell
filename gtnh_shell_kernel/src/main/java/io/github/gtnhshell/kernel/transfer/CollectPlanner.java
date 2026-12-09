package io.github.gtnhshell.kernel.transfer;

import io.github.gtnhshell.kernel.probe.MachinePhase;

/**
 * 值守收产物的判定核心：给定本步读完的现场，决定下一步做什么，以及各计数的新值。
 *
 * <p>
 * 纯函数，不 import 任何游戏类型，也不持有状态：所有计数由调用方传入、由返回值带回。
 * 这样「同一 tick 调两次不会把空闲计数烧完」「输出没搬空就不判机器」这类规则可以直接单测。
 *
 * <p>
 * 判定顺序是本类的核心不变量：超时每步最先判——机器一直有产出时也必须到点收手，否则安全阀失效；
 * 然后看输出，输出没空就去搬（不累计空闲）；输出空了才结算轮次、判轮次上限、判 expect 零命中、
 * 读机器状态、累计空闲。顺序反了会把「输出满导致停」误判成故障，或者让超时永远不触发。
 *
 * <p>
 * 轮次只在「输出由非空变成空」时结算，所以机器产出极快、两次观察之间看不到空的那一刻时，
 * 轮次可能不增长，{@code maxRounds} 也就迟迟不触发。这是口径本身的性质，不当作故障处理。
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
     * 判定在第一步就返回「去搬」，不会看它们。
     *
     * @param outputEmpty   输出侧是否已经搬空
     * @param hadOutput     上次搬空以来输出侧是否出现过内容（用于结算轮次）
     * @param phase         机器阶段，可为 null
     * @param check         配方检查结果 id，可为 null
     * @param progressNow   当前进度
     * @param progressTotal 总进度
     * @param rounds        已收轮次
     * @param idleTicks     已累计的空闲 tick 数
     * @param idleTickStamp 上次累计空闲时的世界 tick
     * @param expectHit     expect 命中笔数
     * @param expectMiss    expect 未命中笔数
     * @param expectActive  是否配置了 expect 名单
     * @param startedMillis 开始时刻，毫秒
     * @param nowMillis     当前时刻，毫秒
     * @param nowTick       当前世界 tick
     */
    public record View(boolean outputEmpty, boolean hadOutput, String phase, String check, int progressNow,
        int progressTotal, int rounds, int idleTicks, long idleTickStamp, int expectHit, int expectMiss,
        boolean expectActive, long startedMillis, long nowMillis, long nowTick) {}

    /**
     * 一步的判定结果。
     *
     * @param action        下一步做什么
     * @param rounds        结算后的轮次
     * @param hadOutput     结算后的「本批出过东西」标记
     * @param idleTicks     结算后的空闲计数
     * @param idleTickStamp 结算后的空闲累计 tick
     * @param nextProbeTick 下次允许推进的 tick；0 表示不限
     * @param reason        结束原因；非结束时为 null
     */
    public record Decision(Action action, int rounds, boolean hadOutput, int idleTicks, long idleTickStamp,
        long nextProbeTick, String reason) {}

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
        if (view.nowMillis() - view.startedMillis() >= limits.timeoutMillis()) {
            // 到点立刻收手：这一批还没搬空，不算一轮，也不再搬当前输出。
            return end(Action.END_DONE, CollectReason.TIMEOUT, view.rounds(), view.hadOutput(), view);
        }
        if (!view.outputEmpty()) {
            // 有东西就搬：不判机器、不累计空闲（输出还在说明机器没停）。
            return new Decision(Action.COLLECT, view.rounds(), true, 0, view.nowTick(), 0L, null);
        }
        int rounds = view.rounds();
        boolean hadOutput = view.hadOutput();
        if (hadOutput) {
            rounds++;
            hadOutput = false;
        }
        if (limits.maxRounds() > 0 && rounds >= limits.maxRounds()) {
            return end(Action.END_DONE, CollectReason.MAX_ROUNDS, rounds, hadOutput, view);
        }
        if (view.expectActive() && view.expectHit() == 0 && view.expectMiss() > 0) {
            return end(Action.END_FAILED, CollectReason.UNEXPECTED_OUTPUT, rounds, hadOutput, view);
        }
        if (MachinePhase.RUNNING.equals(view.phase())) {
            return new Decision(
                Action.WAIT,
                rounds,
                hadOutput,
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
            return end(
                Action.END_DONE,
                CollectReason.ofCheck(view.check()),
                rounds,
                hadOutput,
                view,
                idleTicks,
                idleTickStamp);
        }
        return new Decision(Action.WAIT, rounds, hadOutput, idleTicks, idleTickStamp, view.nowTick() + 1, null);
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
    private static Decision end(Action action, String reason, int rounds, boolean hadOutput, View view) {
        return end(action, reason, rounds, hadOutput, view, view.idleTicks(), view.idleTickStamp());
    }

    /** 结束判定：带空闲计数的版本。 */
    private static Decision end(Action action, String reason, int rounds, boolean hadOutput, View view, int idleTicks,
        long idleTickStamp) {
        return new Decision(action, rounds, hadOutput, idleTicks, idleTickStamp, 0L, reason);
    }
}

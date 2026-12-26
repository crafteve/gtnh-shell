package io.github.gtnhshell.kernel.execution.operator;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.world.World;

import com.google.gson.JsonObject;

import io.github.gtnhshell.kernel.console.ConsoleRegistry;
import io.github.gtnhshell.kernel.console.TileConsole;
import io.github.gtnhshell.kernel.probe.MachineReading;
import io.github.gtnhshell.kernel.probe.SingleMachineReader;
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.Content;
import io.github.gtnhshell.kernel.transfer.CircuitReader;
import io.github.gtnhshell.kernel.transfer.CleanPlanner;
import io.github.gtnhshell.kernel.transfer.CollectJson;
import io.github.gtnhshell.kernel.transfer.CollectLimits;
import io.github.gtnhshell.kernel.transfer.CollectPlanner;
import io.github.gtnhshell.kernel.transfer.CollectReason;
import io.github.gtnhshell.kernel.transfer.CollectTally;
import io.github.gtnhshell.kernel.transfer.MachineContents;
import io.github.gtnhshell.kernel.transfer.MachineTarget;
import io.github.gtnhshell.kernel.transfer.MoveRequest;
import io.github.gtnhshell.kernel.transfer.MoveStep;
import io.github.gtnhshell.kernel.transfer.MoveStepResult;
import io.github.gtnhshell.kernel.transfer.StepRow;
import io.github.gtnhshell.kernel.transfer.TargetPicker;

/**
 * 值守收产物：机器还在跑就一直盯输出，有东西就搬走，直到机器停住。
 *
 * <p>
 * 与清场分工：清场只用于工作前把工作区腾空，机器运行中会拒绝；这里是「机器运行中边出边收」，
 * 解决输出槽堵住导致机器停的问题。数量只记账，绝不按数量结束——GT 的概率副产让数量不可预测。
 *
 * <p>
 * 每步的顺序是硬不变量：先读输出，输出没空就搬一笔并返回；输出空了才读机器状态、判是否该收手。
 * 顺序反了会把「输出满导致停」误判成故障。
 *
 * <p>
 * 只碰主线程能碰的东西，不持有世界与玩家：每步按绑定 id 现查坐标。搬运一律带位置键钉死在一个槽上，
 * 不许按 id 聚合——同种物品可能同时躺在进料槽与产物槽里，聚合会把原料搬走。
 *
 * <p>
 * 失败即停，已经搬走的不回滚；取消回执沿用上次机器读数，输入侧按取消时的现场读取。
 */
public final class CollectOperator extends BaseOperator {

    /** 只要物品。 */
    private static final String CHANNEL_ITEM = "item";

    /** 只要流体。 */
    private static final String CHANNEL_FLUID = "fluid";

    /** 两种都要，缺省。 */
    private static final String CHANNEL_ALL = "all";

    /** 控制台令牌。 */
    private final String consoleId;

    /** 请求参数。 */
    private final JsonObject args;

    /** 是否已经做过一次定位。 */
    private boolean initialized;

    /** 是否已经结束。 */
    private boolean finished;

    /** 限额。 */
    private CollectLimits limits = CollectLimits.of(0, -1);

    /** 目标机器绑定 id。 */
    private String targetId;

    /** 目标，按优先顺序。 */
    private final List<TargetPicker.Target> targets = new ArrayList<>();

    /** 账本。 */
    private CollectTally tally = new CollectTally(List.of());

    /** 只保留回执需要的前几笔，避免长工单持续占用内存。 */
    private final List<StepRow> steps = new ArrayList<>();

    /** 实际搬走的笔数，含部分成功的最后一笔，不受明细上限影响。 */
    private int rounds;

    /** 已累计的空闲 tick 数。 */
    private int idleTicks;

    /** 上次累计空闲时的世界 tick。 */
    private long idleTickStamp;

    /** 下次允许推进的世界 tick。 */
    private long nextProbeTick;

    /** 开始时刻，毫秒。 */
    private long startedMillis;

    /** 是否收物品。 */
    private boolean itemsEnabled = true;

    /** 是否收流体。 */
    private boolean fluidsEnabled = true;

    /** 最近一次机器读数，可为 null。 */
    private MachineReading reading;

    /** 最近的停机原因，可为 null。 */
    private String shutdown;

    /** 最近的统一电路号，可为 null。 */
    private Integer circuit;

    /** 多方块各电路仓的值，缺省为空。 */
    private List<CollectJson.Circuit> circuits = List.of();

    /** 结束原因，终态有效。 */
    private String reason;

    private CollectOperator(String consoleId, JsonObject args) {
        this.consoleId = consoleId;
        this.args = args;
    }

    /**
     * 按参数造一个操作器。
     *
     * @param consoleId 控制台令牌
     * @param args      请求参数
     * @return 操作器；参数对象为空时为 null
     */
    public static CollectOperator of(String consoleId, JsonObject args) {
        return args == null ? null : new CollectOperator(consoleId, args);
    }

    @Override
    public Outcome step() {
        TileConsole console = ConsoleRegistry.find(consoleId);
        if (console == null) {
            return failWith(null, "console_not_loaded");
        }
        World world = console.getWorldObj();
        if (world == null) {
            return failWith(console, "console_not_loaded");
        }
        long tick = world.getTotalWorldTime();
        if (!initialized) {
            String error = prepare(console);
            if (error != null) {
                return failWith(console, error);
            }
            initialized = true;
            startedMillis = System.currentTimeMillis();
        } else if (nextProbeTick > tick) {
            return Outcome.WAITING;
        }
        MachineTarget machine = MachineTarget.resolve(console, targetId);
        if (!machine.ok()) {
            return failMissing(console, machine.failureCode());
        }
        List<MachineContents.Slot> outputs = MachineContents
            .outputs(machine.tile(), machine.meta(), itemsEnabled, fluidsEnabled);
        if (!outputs.isEmpty()) {
            apply(CollectPlanner.decide(view(false, tick), limits));
            return collect(console, outputs.get(0));
        }
        reading = MachineReading.read(machine.meta());
        CollectPlanner.Decision decision = CollectPlanner.decide(view(true, tick), limits);
        apply(decision);
        return switch (decision.action()) {
            case COLLECT -> Outcome.WAITING;
            case WAIT -> Outcome.WAITING;
            case END_DONE -> {
                finished = true;
                reason = decision.reason();
                refreshScene(machine);
                yield done(payload(console));
            }
            case END_FAILED -> {
                finished = true;
                reason = decision.reason();
                refreshScene(machine);
                yield failed(reason, failurePayload(reason, null, console));
            }
        };
    }

    /**
     * 运行中的进度明细。
     *
     * @return 明细 JSON；还没定位或已经结束时为 null
     */
    @Override
    public String progressJson() {
        if (!initialized || finished) {
            return null;
        }
        return CollectJson
            .running(machineView(), rounds, tally.collected(), tally.unexpected(), idleTicks, elapsedSeconds())
            .toString();
    }

    /**
     * 取消时的现场明细。
     *
     * <p>
     * 不刷新机器状态和电路；与其他终态一样，重新定位机器并读取输入侧快照。
     *
     * @return 明细 JSON；还没定位时为 null
     */
    @Override
    public String cancelPayloadJson() {
        if (!initialized) {
            return null;
        }
        return CollectJson.cancelled(scene(CollectReason.CANCELLED, null, ConsoleRegistry.find(consoleId)))
            .toString();
    }

    /** 解析参数与目标；返回失败码或 null。 */
    private String prepare(TileConsole console) {
        Args values = Args.of(args);
        targetId = values.stringOrNull("target");
        if (Args.isEmpty(targetId)) {
            return "bad_argument";
        }
        String channel = values.stringOrNull("channel");
        if (channel == null) {
            channel = CHANNEL_ALL;
        }
        if (!CHANNEL_ITEM.equals(channel) && !CHANNEL_FLUID.equals(channel) && !CHANNEL_ALL.equals(channel)) {
            return "bad_argument";
        }
        itemsEnabled = !CHANNEL_FLUID.equals(channel);
        fluidsEnabled = !CHANNEL_ITEM.equals(channel);
        limits = CollectLimits.of(values.integer("idleTicks", 0), values.integer("stepsLimit", -1));
        List<String> expect = values.strings("expect");
        if (expect == null || !CollectTally.compatible(expect, itemsEnabled, fluidsEnabled)) {
            return "bad_argument";
        }
        tally = new CollectTally(expect);
        TargetPicker.Resolved resolved = TargetPicker.resolve(console, targetId, values.stringOrNull("to"));
        if (!resolved.ok()) {
            return resolved.failureCode();
        }
        targets.clear();
        targets.addAll(resolved.targets());
        return null;
    }

    /** 组一份判定现场。输出非空时不填机器字段：判定会直接返回「去搬」，不会看它们。 */
    private CollectPlanner.View view(boolean outputEmpty, long tick) {
        boolean machineKnown = outputEmpty && reading != null;
        return new CollectPlanner.View(
            outputEmpty,
            machineKnown ? reading.phase() : null,
            machineKnown ? reading.check() : null,
            machineKnown ? reading.progressNow() : 0,
            machineKnown ? reading.progressTotal() : 0,
            idleTicks,
            idleTickStamp,
            tally.expectHit(),
            tally.expectMiss(),
            tally.expectActive(),
            tick);
    }

    /** 把判定的计数新值写回；轮次由搬运成功时自己累加，不归判定管。 */
    private void apply(CollectPlanner.Decision decision) {
        idleTicks = decision.idleTicks();
        idleTickStamp = decision.idleTickStamp();
        nextProbeTick = decision.nextProbeTick();
    }

    /**
     * 搬一个槽。
     *
     * <p>
     * 带位置键钉死在这个槽上；目标按优先顺序试，装不下就换下一个，一个都装不下才算 {@code dest_full}。
     * 部分成功（搬了一部分又报错）也如实记账，随后失败即停。
     */
    private Outcome collect(TileConsole console, MachineContents.Slot slot) {
        Content content = slot.content();
        boolean fluid = content.fluidId() != null;
        long amount = CleanPlanner.amountOf(content);
        for (TargetPicker.Target target : targets) {
            if (fluid ? !target.fluids() : !target.items()) {
                continue;
            }
            MoveStepResult result = MoveStep.run(console, request(slot.key(), content, target.id(), amount));
            long moved = result.moved();
            if (moved > 0L) {
                rounds++;
                tally.add(content, moved);
                if (steps.size() < limits.stepsLimit()) {
                    steps.add(
                        new StepRow(
                            fluid ? "fluid" : "item",
                            fluid ? content.fluidId() : content.itemId(),
                            fluid ? null : content.nbt(),
                            target.id(),
                            amount,
                            moved,
                            null,
                            null));
                }
                return result.ok() ? Outcome.CONTINUE : failWith(console, result.failureCode());
            }
            if (!result.ok() && !CollectReason.DEST_FULL.equals(result.failureCode())) {
                return failWith(console, result.failureCode());
            }
        }
        return failWith(console, CollectReason.DEST_FULL);
    }

    /** 按一个输出位置造搬运请求；来源是目标机器，来源键钉死到槽。 */
    private MoveRequest request(String fromKey, Content content, String toId, long amount) {
        boolean fluid = content.fluidId() != null;
        Integer maxStack = fluid ? null : MoveStep.maxStackOf(content.itemId());
        return new MoveRequest(
            fluid ? content.fluidId() : content.itemId(),
            fluid,
            amount,
            fluid ? null : content.nbt(),
            targetId,
            toId,
            fromKey,
            null,
            limits.stepsLimit(),
            maxStack == null ? 64 : maxStack);
    }

    /** 终态前补一次现场：停机原因与电路只在终态回执里要，不每个空闲 tick 都扫一遍电路仓。 */
    private void refreshScene(MachineTarget machine) {
        shutdown = SingleMachineReader.shutdownOf(machine.tile(), machine.meta());
        CircuitReader.Reading read = CircuitReader.read(machine);
        circuit = read.value();
        List<CollectJson.Circuit> rows = new ArrayList<>();
        for (CircuitReader.Row row : read.rows()) {
            rows.add(new CollectJson.Circuit(row.hatch(), row.circuit()));
        }
        circuits = rows;
    }

    /** 回执里的机器读数；一次都没读到过时为 null。 */
    private CollectJson.Machine machineView() {
        if (reading == null && shutdown == null && circuit == null) {
            return null;
        }
        return new CollectJson.Machine(
            reading == null ? null : reading.phase(),
            reading == null ? 0 : reading.progressNow(),
            reading == null ? 0 : reading.progressTotal(),
            reading == null ? null : reading.check(),
            shutdown,
            circuit,
            circuits);
    }

    /** 成功回执。 */
    private String payload(TileConsole console) {
        return CollectJson.done(scene(reason, null, console))
            .toString();
    }

    /** 失败回执：{@code reason} 同时就是失败码，{@code detail} 给更精确的世界层码。 */
    private String failurePayload(String failureReason, String detail, TileConsole console) {
        return CollectJson.failure(scene(failureReason, detail, console))
            .toString();
    }

    /**
     * 组一份终态现场。
     *
     * <p>
     * 输入快照只在这里读一次：它回答的是「料用完了」还是「料还在但机器不跑」，
     * running 回执里不带它，长任务里每步扫输入没有意义。
     */
    private CollectJson.Scene scene(String sceneReason, String detail, TileConsole console) {
        return new CollectJson.Scene(
            sceneReason,
            detail,
            machineView(),
            rounds,
            inputRows(console),
            tally.collected(),
            tally.unexpected(),
            steps,
            limits.stepsLimit());
    }

    /** 读输入侧当前内容，按 id 汇总；机器已经不在或还没定位时给空清单。 */
    private List<CollectTally.Row> inputRows(TileConsole console) {
        if (console == null || targetId == null) {
            return List.of();
        }
        MachineTarget machine = MachineTarget.resolve(console, targetId);
        if (!machine.ok()) {
            return List.of();
        }
        List<Content> contents = new ArrayList<>();
        for (MachineContents.Slot slot : MachineContents
            .inputs(machine.tile(), machine.meta(), itemsEnabled, fluidsEnabled)) {
            contents.add(slot.content());
        }
        return CollectTally.rowsOf(contents);
    }

    /** 机器不在了：原因统一报 machine_missing，具体为什么进 detail。 */
    private Outcome failMissing(TileConsole console, String code) {
        return failed(CollectReason.MACHINE_MISSING, failurePayload(CollectReason.MACHINE_MISSING, code, console));
    }

    /** 其余失败：原因与失败码同名。 */
    private Outcome failWith(TileConsole console, String code) {
        return failed(code, failurePayload(code, null, console));
    }

    /** 已运行的秒数。 */
    private long elapsedSeconds() {
        if (!initialized) {
            return 0L;
        }
        return Math.max(0L, (System.currentTimeMillis() - startedMillis) / 1000L);
    }
}

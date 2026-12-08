package io.github.gtnhshell.kernel.execution.operator;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.inventory.IInventory;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraftforge.fluids.IFluidHandler;

import com.google.gson.JsonObject;

import gregtech.api.interfaces.metatileentity.IMetaTileEntity;
import gregtech.api.interfaces.tileentity.IGregTechTileEntity;
import gregtech.api.metatileentity.implementations.MTEBasicMachine;
import gregtech.api.metatileentity.implementations.MTEMultiBlockBase;
import io.github.gtnhshell.kernel.ae.ConsoleGrid;
import io.github.gtnhshell.kernel.console.Binding;
import io.github.gtnhshell.kernel.console.ConsoleRegistry;
import io.github.gtnhshell.kernel.console.NamedBinding;
import io.github.gtnhshell.kernel.console.TileConsole;
import io.github.gtnhshell.kernel.probe.MachinePhase;
import io.github.gtnhshell.kernel.probe.Reflect;
import io.github.gtnhshell.kernel.probe.SingleMachineReader;
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.Content;
import io.github.gtnhshell.kernel.transfer.CleanJson;
import io.github.gtnhshell.kernel.transfer.CleanLimits;
import io.github.gtnhshell.kernel.transfer.CleanPlanner;
import io.github.gtnhshell.kernel.transfer.EndpointView;
import io.github.gtnhshell.kernel.transfer.Endpoints;
import io.github.gtnhshell.kernel.transfer.IEndpoint;
import io.github.gtnhshell.kernel.transfer.MachineSlots;
import io.github.gtnhshell.kernel.transfer.MoveRequest;
import io.github.gtnhshell.kernel.transfer.MoveStep;
import io.github.gtnhshell.kernel.transfer.MoveStepResult;
import io.github.gtnhshell.kernel.transfer.UncleanableHatches;

/**
 * 清场：工作前把一台 GT 机器的工作区清空，输入输出槽与罐里的东西搬到 ME 网络或仓库。
 *
 * <p>
 * 只用于工作前清理工作区，不用于收产物：收产物是搬运（{@code run_move}）的事，不要拿本操作器代劳。
 *
 * <p>
 * 一次 step 只做一步搬运，做完返回 CONTINUE，由队列按 8ms 预算决定本 tick 还能不能再做。
 * 每一步之前重读来源并核对数量，发现比上一次多就报 {@code source_increased}，不追着无限源清。
 *
 * <p>
 * 失败即停，已经搬走的不回滚；调用方重试前必须看回执里的 steps，避免把同一批东西再搬一次。
 * 取消后只回 {@code cancelled}，不带步骤，取消后先查现状再决定是否重试。
 */
public final class CleanOperator extends BaseOperator {

    /** ME 网络的保留 id。 */
    private static final String AE = "ae";

    /** 两种来源通道的取值。 */
    private static final String SCOPE_ITEMS = "items";

    /** 流体通道。 */
    private static final String SCOPE_FLUIDS = "fluids";

    /** 两种都清。 */
    private static final String SCOPE_BOTH = "both";

    /** 控制台令牌。 */
    private final String consoleId;

    /** 请求参数。 */
    private final JsonObject args;

    /** 是否已经做过预检。 */
    private boolean initialized;

    /** 是否已经清完。 */
    private boolean finished;

    /** 来源 id。 */
    private String fromId;

    /** 限额。 */
    private CleanLimits limits = CleanLimits.of(0, 0L, 0L, CleanLimits.DEFAULT_STEPS_LIMIT);

    /** 是否清物品。 */
    private boolean itemsEnabled = true;

    /** 是否清流体。 */
    private boolean fluidsEnabled = true;

    /** 已执行的步骤。 */
    private final List<CleanJson.StepRow> steps = new ArrayList<>();

    /** 被跳过的仓。 */
    private final List<CleanJson.SkipRow> skipped = new ArrayList<>();

    /** 目标，按优先顺序。 */
    private final List<Target> targets = new ArrayList<>();

    /** 当前剩余内容。 */
    private Map<String, Content> remaining = new LinkedHashMap<>();

    /** 上一次搬完后的剩余量，用于检测外部补料。 */
    private Map<String, Long> expected = new LinkedHashMap<>();

    /** 已搬走的物品件数。 */
    private long movedItems;

    /** 已搬走的流体量。 */
    private long movedFluid;

    private CleanOperator(String consoleId, JsonObject args) {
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
    public static CleanOperator of(String consoleId, JsonObject args) {
        return args == null ? null : new CleanOperator(consoleId, args);
    }

    @Override
    public Outcome step() {
        TileConsole console = ConsoleRegistry.find(consoleId);
        if (console == null) {
            return failWith("console_not_loaded");
        }
        if (!initialized) {
            String error = prepare(console);
            if (error != null) {
                return failWith(error);
            }
            initialized = true;
            return finished ? done(payload()) : Outcome.CONTINUE;
        }
        String error = advance(console);
        if (error != null) {
            return failWith(error);
        }
        return finished ? done(payload()) : Outcome.CONTINUE;
    }

    /** 解析来源、读内容、预检、定目标；返回失败码或 null。 */
    private String prepare(TileConsole console) {
        Args values = Args.of(args);
        fromId = values.stringOrNull("from");
        if (Args.isEmpty(fromId)) {
            return "bad_argument";
        }
        String scope = values.stringOrNull("scope");
        if (scope == null) {
            scope = SCOPE_BOTH;
        }
        if (!SCOPE_ITEMS.equals(scope) && !SCOPE_FLUIDS.equals(scope) && !SCOPE_BOTH.equals(scope)) {
            return "bad_argument";
        }
        itemsEnabled = !SCOPE_FLUIDS.equals(scope);
        fluidsEnabled = !SCOPE_ITEMS.equals(scope);
        limits = CleanLimits.of(
            intArg(values, "kindsLimit", 0),
            longArg(values, "maxItem", 0L),
            longArg(values, "maxFluid", 0L),
            intArg(values, "steps", CleanLimits.DEFAULT_STEPS_LIMIT));
        World world = console.getWorldObj();
        if (world == null) {
            return "console_not_loaded";
        }
        Binding binding = console.bindings()
            .byId(fromId);
        if (binding == null) {
            return "not_a_machine";
        }
        if (binding.dim() != world.provider.dimensionId) {
            return "dimension_mismatch";
        }
        if (!world.blockExists(binding.x(), binding.y(), binding.z())) {
            return "unloaded";
        }
        TileEntity tile = world.getTileEntity(binding.x(), binding.y(), binding.z());
        if (tile == null) {
            return "unloaded";
        }
        IMetaTileEntity meta = metaOf(tile);
        if (!isMachine(meta)) {
            return "not_a_machine";
        }
        if (meta instanceof MTEMultiBlockBase multi && !Boolean.TRUE.equals(Reflect.boolField(multi, "mMachine"))) {
            return "not_formed";
        }
        Source source = readSource(tile, meta);
        if (source.error() != null) {
            return source.error();
        }
        remaining = source.contents();
        expected = CleanPlanner.amounts(remaining);
        skipped.clear();
        skipped.addAll(source.skipped());
        String precheck = CleanPlanner.precheck(remaining, limits);
        if (precheck != null) {
            return precheck;
        }
        String targetError = resolveTargets(console, world);
        if (targetError != null) {
            return targetError;
        }
        finished = remaining.isEmpty();
        return null;
    }

    /** 重读来源，搬一步；返回失败码或 null。 */
    private String advance(TileConsole console) {
        World world = console.getWorldObj();
        if (world == null) {
            return "console_not_loaded";
        }
        Binding binding = console.bindings()
            .byId(fromId);
        if (binding == null) {
            return "not_a_machine";
        }
        if (binding.dim() != world.provider.dimensionId) {
            return "dimension_mismatch";
        }
        if (!world.blockExists(binding.x(), binding.y(), binding.z())) {
            return "unloaded";
        }
        TileEntity tile = world.getTileEntity(binding.x(), binding.y(), binding.z());
        if (tile == null) {
            return "unloaded";
        }
        IMetaTileEntity meta = metaOf(tile);
        if (!isMachine(meta)) {
            return "not_a_machine";
        }
        Source source = readSource(tile, meta);
        if (source.error() != null) {
            return source.error();
        }
        String increased = CleanPlanner.increased(source.contents(), expected);
        if (increased != null) {
            return increased;
        }
        remaining = source.contents();
        String key = CleanPlanner.pick(remaining);
        if (key == null) {
            finished = true;
            return null;
        }
        Content content = remaining.get(key);
        long amount = CleanPlanner.amountOf(content);
        boolean fluid = content.fluidId() != null;
        List<CleanPlanner.TargetCapacity> capacities = new ArrayList<>();
        for (Target target : targets) {
            if (fluid && !target.fluids()) {
                continue;
            }
            if (!fluid && !target.items()) {
                continue;
            }
            long capacity = capacityOf(console, target.id(), content, amount);
            if (capacity > 0L) {
                capacities.add(new CleanPlanner.TargetCapacity(target.id(), capacity));
            }
        }
        CleanPlanner.Allocation allocation = CleanPlanner.allocate(amount, capacities);
        if (allocation == null) {
            return "dest_full";
        }
        MoveStepResult result = MoveStep.run(console, requestFor(content, allocation.targetId(), allocation.amount()));
        long moved = result.moved();
        if (moved > 0L) {
            // 中途失败也可能已经搬了一部分：如实记账，不回滚，与搬运的 partial 契约一致。
            CleanPlanner.subtract(remaining, key, moved);
            expected = CleanPlanner.amounts(remaining);
            if (fluid) {
                movedFluid += moved;
            } else {
                movedItems += moved;
            }
            steps.add(
                new CleanJson.StepRow(
                    fluid ? "fluid" : "item",
                    fluid ? content.fluidId() : content.itemId(),
                    fluid ? null : content.nbt(),
                    allocation.targetId(),
                    allocation.amount(),
                    moved));
        }
        if (!result.ok()) {
            return result.failureCode();
        }
        return moved > 0L ? null : "dest_full";
    }

    /** 读来源内容与跳过清单；运行中直接拒绝。 */
    private Source readSource(TileEntity tile, IMetaTileEntity meta) {
        if (isRunning(meta)) {
            return Source.error("machine_running");
        }
        List<Content> contents = new ArrayList<>();
        if (itemsEnabled) {
            for (MachineSlots.ItemSlot slot : MachineSlots.items(tile, true)) {
                if (slot.content() != null) {
                    contents.add(slot.content());
                }
            }
        }
        if (fluidsEnabled) {
            for (MachineSlots.FluidSlot slot : MachineSlots.fluids(tile, true)) {
                contents.addAll(slot.contents());
            }
        }
        List<CleanJson.SkipRow> skips = new ArrayList<>();
        if (meta instanceof MTEMultiBlockBase multi) {
            for (MachineSlots.HatchRef ref : MachineSlots.hatches(multi)) {
                if (ref.uncleanable()) {
                    skips.add(new CleanJson.SkipRow(ref.id(), UncleanableHatches.SKIP_FLUID_GENERATOR));
                }
            }
        }
        return new Source(CleanPlanner.aggregate(contents), skips, null);
    }

    /** 定目标：显式就用显式的，否则 AE 优先、再按绑定顺序找容器。 */
    private String resolveTargets(TileConsole console, World world) {
        String to = Args.of(args)
            .stringOrNull("to");
        if (to != null) {
            Target target = targetOf(console, world, to);
            if (target == null) {
                return "bad_target";
            }
            targets.add(target);
            return null;
        }
        if (aeOnline(console)) {
            targets.add(new Target(AE, true, true));
        }
        for (NamedBinding named : console.namedBindings()) {
            if (named.id()
                .equals(fromId)) {
                continue;
            }
            Target target = targetOf(console, world, named.id());
            if (target != null) {
                targets.add(target);
            }
        }
        return targets.isEmpty() ? "no_target" : null;
    }

    /** 解析一个候选目标；机器、未加载、不是容器都返回 null。 */
    private Target targetOf(TileConsole console, World world, String id) {
        if (AE.equals(id)) {
            return new Target(AE, true, true);
        }
        Binding binding = console.bindings()
            .byId(id);
        if (binding == null || binding.dim() != world.provider.dimensionId) {
            return null;
        }
        if (!world.blockExists(binding.x(), binding.y(), binding.z())) {
            return null;
        }
        TileEntity tile = world.getTileEntity(binding.x(), binding.y(), binding.z());
        if (tile == null) {
            return null;
        }
        if (isMachine(metaOf(tile))) {
            return null;
        }
        boolean items = tile instanceof IInventory;
        boolean fluids = tile instanceof IFluidHandler;
        if (!items && !fluids) {
            return null;
        }
        return new Target(id, items, fluids);
    }

    /** 目标对一种内容还能收多少。 */
    private long capacityOf(TileConsole console, String targetId, Content content, long amount) {
        IEndpoint endpoint = Endpoints.of(targetId, console);
        if (endpoint == null) {
            return 0L;
        }
        MoveRequest probe = requestFor(content, targetId, amount);
        EndpointView view = endpoint.view(probe, true);
        if (!view.loaded()) {
            return 0L;
        }
        boolean fluid = content.fluidId() != null;
        long capacity = 0L;
        for (EndpointView.Position position : view.positions()) {
            if (position.fluid() == fluid) {
                capacity += Math.max(0L, position.capacity());
            }
        }
        return capacity;
    }

    /** 按内容造一个搬运请求；槽与仓都留给规划层自动挑。 */
    private MoveRequest requestFor(Content content, String targetId, long amount) {
        if (content.fluidId() != null) {
            return new MoveRequest(
                content.fluidId(),
                true,
                amount,
                null,
                fromId,
                targetId,
                null,
                null,
                limits.stepsLimit(),
                64);
        }
        Integer maxStack = MoveStep.maxStackOf(content.itemId());
        return new MoveRequest(
            content.itemId(),
            false,
            amount,
            content.nbt(),
            fromId,
            targetId,
            null,
            null,
            limits.stepsLimit(),
            maxStack == null ? 64 : maxStack);
    }

    /** 成功回执。 */
    private String payload() {
        List<String> targetIds = new ArrayList<>();
        for (Target target : targets) {
            targetIds.add(target.id());
        }
        return CleanJson.success(fromId, targetIds, steps, skipped, limits.stepsLimit(), movedItems, movedFluid)
            .toString();
    }

    /** 失败回执。 */
    private Outcome failWith(String code) {
        return failed(
            code,
            CleanJson.failure(code, fromId, steps, skipped, steps.size())
                .toString());
    }

    /** 机器是否在跑。 */
    private static boolean isRunning(IMetaTileEntity meta) {
        int now;
        int total;
        if (meta instanceof MTEBasicMachine single) {
            now = single.mProgresstime;
            total = single.mMaxProgresstime;
        } else if (meta instanceof MTEMultiBlockBase multi) {
            Integer nowValue = Reflect.intField(multi, "mProgresstime");
            Integer totalValue = Reflect.intField(multi, "mMaxProgresstime");
            now = nowValue == null ? 0 : nowValue;
            total = totalValue == null ? 0 : totalValue;
        } else {
            return false;
        }
        return MachinePhase.RUNNING.equals(MachinePhase.of(SingleMachineReader.checkOf(meta), now, total));
    }

    /** 是不是 GT 加工机器。 */
    private static boolean isMachine(IMetaTileEntity meta) {
        return meta instanceof MTEBasicMachine || meta instanceof MTEMultiBlockBase;
    }

    /** 取元实体。 */
    private static IMetaTileEntity metaOf(TileEntity tile) {
        return tile instanceof IGregTechTileEntity gregtech ? gregtech.getMetaTileEntity() : null;
    }

    /** 控制台的 ME 网络是否在线。 */
    private static boolean aeOnline(TileConsole console) {
        ConsoleGrid grid = console.grid();
        return grid != null && grid.isOnline();
    }

    /** 取整数参数。 */
    private static int intArg(Args values, String name, int fallback) {
        Long value = values.longValue(name);
        if (value == null) {
            return fallback;
        }
        return (int) Math.max(Integer.MIN_VALUE, Math.min(Integer.MAX_VALUE, value));
    }

    /** 取长整数参数。 */
    private static long longArg(Args values, String name, long fallback) {
        Long value = values.longValue(name);
        return value == null ? fallback : value;
    }

    /**
     * 一个目标及其能接受的通道。
     *
     * @param id     目标 id
     * @param items  能否收物品
     * @param fluids 能否收流体
     */
    private record Target(String id, boolean items, boolean fluids) {}

    /**
     * 一次读取的来源内容。
     *
     * @param contents 聚合后的内容
     * @param skipped  被跳过的仓
     * @param error    失败码；成功时 null
     */
    private record Source(Map<String, Content> contents, List<CleanJson.SkipRow> skipped, String error) {

        private static Source error(String code) {
            return new Source(Map.of(), List.of(), code);
        }
    }
}

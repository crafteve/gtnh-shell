package io.github.gtnhshell.kernel.transfer;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;

import gregtech.api.interfaces.IConfigurationCircuitSupport;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.implementations.MTEMultiBlockBase;
import gregtech.api.util.GTUtility;
import io.github.gtnhshell.kernel.console.TileConsole;
import io.github.gtnhshell.kernel.probe.CircuitValue;
import io.github.gtnhshell.kernel.probe.MachineState;

/**
 * 一次配电路：把一台 GT 机器的虚拟电路板槽统一设成同一号，或清空。
 *
 * <p>
 * 只碰 {@code getCircuitSlot()} 那一格，不扫描、不递归、不找「像电路板的物品」：真实物品
 * （包括编程电路）在普通槽位里，属于库存，搬运是搬运工具的事。这里改的是机器配置，
 * 0 表示直接写 null，1–24 写 {@code GTUtility.getIntegratedCircuit(n)}。
 *
 * <p>
 * 失败即停，不回滚已经写好的槽；调用方按行结果如实报告。
 */
public final class CircuitStep {

    /** 允许的电路号下限。 */
    private static final int MIN_CIRCUIT = 0;

    /** 允许的电路号上限。 */
    private static final int MAX_CIRCUIT = 24;

    private CircuitStep() {}

    /**
     * 执行一次配电路。
     *
     * @param console  控制台
     * @param targetId 绑定 id
     * @param circuit  0–24；0 表示清空
     * @return 结构化结果；失败码在结果里，不抛异常
     */
    public static CircuitResult run(TileConsole console, String targetId, int circuit) {
        if (circuit < MIN_CIRCUIT || circuit > MAX_CIRCUIT) {
            return CircuitResult.failed(targetId, circuit, "bad_circuit");
        }
        MachineTarget target = MachineTarget.resolve(console, targetId);
        if (!target.ok()) {
            return CircuitResult.failed(targetId, circuit, target.failureCode());
        }
        if (MachineState.isRunning(target.meta())) {
            return CircuitResult.failed(targetId, circuit, "machine_running");
        }
        if (target.multiblock()) {
            return multiblock(target, circuit);
        }
        return single(target, circuit);
    }

    /** 单方块：机器自己就是电路槽的宿主。 */
    private static CircuitResult single(MachineTarget target, int circuit) {
        if (!(target.meta() instanceof IConfigurationCircuitSupport support)) {
            return CircuitResult.failed(target.id(), circuit, "not_configurable");
        }
        IInventory inventory = inventoryOf(target.tile());
        if (inventory == null || support.getCircuitSlot() < 0) {
            return CircuitResult.failed(target.id(), circuit, "not_configurable");
        }
        List<CircuitResult.Row> rows = new ArrayList<>();
        List<CircuitResult.SkipRow> skipped = new ArrayList<>();
        String error = write(inventory, support.getCircuitSlot(), circuit, target.id(), rows);
        return new CircuitResult(target.id(), circuit, "single", rows, skipped, error);
    }

    /** 多方块：遍历所有带虚拟电路板槽的仓，统一写同一号。 */
    private static CircuitResult multiblock(MachineTarget target, int circuit) {
        MTEMultiBlockBase multi = (MTEMultiBlockBase) target.meta();
        List<CircuitResult.Row> rows = new ArrayList<>();
        List<CircuitResult.SkipRow> skipped = new ArrayList<>();
        for (MachineSlots.HatchRef ref : MachineSlots.circuitHatches(multi)) {
            IInventory inventory = inventoryOf(ref.hatch());
            int slot = ((IConfigurationCircuitSupport) ref.hatch()).getCircuitSlot();
            if (inventory == null || slot < 0) {
                skipped.add(new CircuitResult.SkipRow(ref.id(), "no_circuit_slot"));
                continue;
            }
            String error = write(inventory, slot, circuit, ref.id(), rows);
            if (error != null) {
                return new CircuitResult(target.id(), circuit, "multiblock", rows, skipped, error);
            }
        }
        if (rows.isEmpty() && skipped.isEmpty()) {
            return CircuitResult.failed(target.id(), circuit, "not_configurable");
        }
        return new CircuitResult(target.id(), circuit, "multiblock", rows, skipped, null);
    }

    /**
     * 写一个虚拟电路板槽；返回失败码或 null。
     *
     * <p>
     * 只改这一格：0 写 null，n 写编程电路。读改前值失败按空槽处理，不影响写入。
     */
    private static String write(IInventory inventory, int slot, int circuit, String hatchId,
        List<CircuitResult.Row> rows) {
        Integer previous;
        try {
            previous = CircuitValue.of(inventory.getStackInSlot(slot));
        } catch (RuntimeException e) {
            previous = null;
        }
        if (circuit != 0 && previous != null && previous == circuit) {
            rows.add(CircuitResult.row(hatchId, previous, previous));
            return null;
        }
        ItemStack wanted = circuit == 0 ? null : GTUtility.getIntegratedCircuit(circuit);
        try {
            inventory.setInventorySlotContents(slot, wanted);
        } catch (RuntimeException e) {
            return "write_failed";
        }
        rows.add(CircuitResult.row(hatchId, previous, circuit == 0 ? null : circuit));
        return null;
    }

    /** 方块实体的库存。 */
    private static IInventory inventoryOf(TileEntity tile) {
        return tile instanceof IInventory inventory ? inventory : null;
    }

    /** 仓的库存。 */
    private static IInventory inventoryOf(MetaTileEntity hatch) {
        if (hatch == null) {
            return null;
        }
        try {
            Object hatchTile = hatch.getBaseMetaTileEntity();
            return hatchTile instanceof IInventory inventory ? inventory : null;
        } catch (RuntimeException e) {
            return null;
        }
    }
}

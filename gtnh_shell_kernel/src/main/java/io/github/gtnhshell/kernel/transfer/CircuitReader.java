package io.github.gtnhshell.kernel.transfer;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import net.minecraft.inventory.IInventory;

import gregtech.api.interfaces.IConfigurationCircuitSupport;
import gregtech.api.metatileentity.implementations.MTEMultiBlockBase;
import io.github.gtnhshell.kernel.probe.CircuitValue;

/**
 * 读一台机器当前的电路配置：只读，不写。
 *
 * <p>
 * 配电路是另一件事（{@link CircuitStep}）：这里只回答「这次是在什么电路下跑的」，
 * 供回执留痕。单方块读它自己的槽，多方块读各个带虚拟电路板槽的仓，只认
 * {@code IConfigurationCircuitSupport}，不去猜哪个物品像电路板。
 *
 * <p>
 * 多方块各仓的值不一致时 {@code value} 给 null，并把每个仓的值放进 {@code rows}：
 * 与其挑一个值蒙人，不如如实报告「没统一」。
 */
public final class CircuitReader {

    private CircuitReader() {}

    /**
     * 一次读取的结果。
     *
     * @param value 统一电路号；读不到或多方块各仓不一致时为 null
     * @param rows  多方块各仓的值；单方块时为空
     */
    public record Reading(Integer value, List<Row> rows) {

        /**
         * 空结果。
         *
         * @return 既没有统一值也没有分行
         */
        public static Reading none() {
            return new Reading(null, List.of());
        }
    }

    /**
     * 一个电路仓的当前值。
     *
     * @param hatch   仓 id
     * @param circuit 电路号，可为 null
     */
    public record Row(String hatch, Integer circuit) {}

    /**
     * 读一台机器。
     *
     * @param target 已解析的机器目标，可为 null
     * @return 读取结果；读不到时为空结果，不抛异常
     */
    public static Reading read(MachineTarget target) {
        if (target == null || !target.ok()) {
            return Reading.none();
        }
        if (!(target.meta() instanceof MTEMultiBlockBase multi)) {
            if (!(target.meta() instanceof IConfigurationCircuitSupport support)) {
                return Reading.none();
            }
            return new Reading(readSlot(MachineSlots.inventoryOf(target.tile()), support.getCircuitSlot()), List.of());
        }
        List<Row> rows = new ArrayList<>();
        Integer common = null;
        boolean first = true;
        boolean conflict = false;
        for (MachineSlots.HatchRef ref : MachineSlots.circuitHatches(multi)) {
            Integer value = readSlot(
                MachineSlots.inventoryOf(ref.hatch()),
                ((IConfigurationCircuitSupport) ref.hatch()).getCircuitSlot());
            rows.add(new Row(ref.id(), value));
            if (first) {
                common = value;
                first = false;
            } else if (!Objects.equals(common, value)) {
                conflict = true;
            }
        }
        return new Reading(first || conflict ? null : common, rows);
    }

    /**
     * 一个虚拟电路板槽的值。
     *
     * <p>
     * 空槽给 0 而不是 null：「没配电路」与「电路是 0 号」在 GT 的口径里是同一件事（0 就是清空），
     * 给 null 会让回执里的 circuit 字段整个消失，AI 就没法拿它对照自己设过什么。
     * 只有真正读不到（库存为空、槽位越界、读的时候抛异常）才给 null。
     *
     * <p>
     * 读取路径与 {@link CircuitStep} 的写入路径是同一套：同一个库存、同一个
     * {@code getCircuitSlot()} 下标，否则读写的不是同一格。
     *
     * @param inventory 电路槽所在库存，可为 null
     * @param slot      槽位，来自 {@code IConfigurationCircuitSupport#getCircuitSlot()}
     * @return 电路号；读不到时为 null
     */
    static Integer readSlot(IInventory inventory, int slot) {
        if (inventory == null || slot < 0 || slot >= inventory.getSizeInventory()) {
            return null;
        }
        try {
            net.minecraft.item.ItemStack stack = inventory.getStackInSlot(slot);
            if (stack == null) {
                return 0;
            }
            return CircuitValue.of(stack);
        } catch (RuntimeException error) {
            return null;
        }
    }
}

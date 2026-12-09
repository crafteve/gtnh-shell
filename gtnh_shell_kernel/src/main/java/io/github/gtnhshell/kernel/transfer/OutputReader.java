package io.github.gtnhshell.kernel.transfer;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.fluids.FluidTankInfo;

import gregtech.api.interfaces.metatileentity.IMetaTileEntity;
import gregtech.api.metatileentity.implementations.MTEMultiBlockBase;
import io.github.gtnhshell.kernel.probe.Reflect;
import io.github.gtnhshell.kernel.probe.SlotReader;
import io.github.gtnhshell.kernel.probe.Stacks;
import io.github.gtnhshell.kernel.probe.TankLayout;
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.Content;

/**
 * 读一台机器的输出侧：能搬走的槽与罐的内容。
 *
 * <p>
 * 只读不写。输出侧的判定只在这里：单方块取输出物品槽与出罐，多方块取输出总线与输出仓。
 * 输入侧一律不碰——同种物品可能同时躺在进料槽与产物槽里，混在一起读就会被搬走原料。
 *
 * <p>
 * 每个位置带一个位置键：物品是槽号或「仓 id:槽号」，流体是仓 id 或 {@code fluid}。
 * 调用方拿这个键当搬运请求的 {@code fromKey}，把搬运钉死在一个槽上，而不是按 id 在全机器里搜。
 */
public final class OutputReader {

    /** 单方块流体的位置键，与槽位枚举保持同一个值。 */
    private static final String FLUID_KEY = "fluid";

    private OutputReader() {}

    /**
     * 一个输出位置。
     *
     * @param key     位置键，直接用作搬运请求的 fromKey
     * @param content 内容
     */
    public record Slot(String key, Content content) {}

    /**
     * 读输出侧。
     *
     * @param tile   方块实体
     * @param meta   机器元实体
     * @param items  是否读物品
     * @param fluids 是否读流体
     * @return 有内容的输出位置，按物品在前、流体在后的固定顺序
     */
    public static List<Slot> read(TileEntity tile, IMetaTileEntity meta, boolean items, boolean fluids) {
        List<Slot> slots = new ArrayList<>();
        if (items) {
            for (MachineSlots.ItemSlot slot : MachineSlots.items(tile, true)) {
                if (slot.output() && slot.content() != null) {
                    slots.add(new Slot(slot.key(), slot.content()));
                }
            }
        }
        if (fluids) {
            addFluids(slots, tile, meta);
        }
        return slots;
    }

    /** 流体输出：多方块按输出仓，单方块按出罐区间。 */
    private static void addFluids(List<Slot> slots, TileEntity tile, IMetaTileEntity meta) {
        if (meta instanceof MTEMultiBlockBase) {
            for (MachineSlots.FluidSlot slot : MachineSlots.fluids(tile, true)) {
                if (!slot.output()) {
                    continue;
                }
                for (Content content : CleanPlanner.aggregate(slot.contents())
                    .values()) {
                    slots.add(new Slot(slot.key(), content));
                }
            }
            return;
        }
        List<FluidTankInfo> tanks = SlotReader.tanksOf(tile);
        TankLayout.Range output = TankLayout.output(
            Reflect.boolField(meta, "hasInputFluidSlot"),
            Reflect.boolField(meta, "hasOutputFluidSlot"),
            tanks.size());
        if (output.isEmpty()) {
            return;
        }
        List<Content> contents = new ArrayList<>();
        for (int index = output.start(); index < Math.min(output.end(), tanks.size()); index++) {
            FluidTankInfo tank = tanks.get(index);
            Content content = tank == null ? null : Stacks.fluid(tank.fluid);
            if (content != null) {
                contents.add(content);
            }
        }
        for (Content content : CleanPlanner.aggregate(contents)
            .values()) {
            slots.add(new Slot(FLUID_KEY, content));
        }
    }
}

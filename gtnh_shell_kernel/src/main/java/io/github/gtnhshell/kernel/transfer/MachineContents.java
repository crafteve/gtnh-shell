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
 * 读一台机器某一侧的槽与罐：输出侧用来搬，输入侧只用来给回执留现场。
 *
 * <p>
 * 只读不写。两侧的判定都只在这里：单方块按自己的输出槽与进出罐，多方块按输出总线、输出仓、
 * 输入总线、输入仓。ME 仓与压缩总线这类虚拟库存由槽位枚举先排掉，不在这里再判一次。
 *
 * <p>
 * 每个位置带一个位置键：物品是槽号或「仓 id:槽号」，流体是仓 id 或 {@code fluid}。
 * 搬运拿这个键当请求的 {@code fromKey}，把搬运钉死在一个槽上，而不是按 id 在全机器里搜。
 */
public final class MachineContents {

    /** 单方块流体的位置键，与槽位枚举保持同一个值。 */
    private static final String FLUID_KEY = "fluid";

    private MachineContents() {}

    /**
     * 一个位置。
     *
     * @param key     位置键，输出侧直接用作搬运请求的 fromKey
     * @param content 内容
     */
    public record Slot(String key, Content content) {}

    /**
     * 读输出侧：能搬走的槽与罐。
     *
     * @param tile   方块实体
     * @param meta   机器元实体
     * @param items  是否读物品
     * @param fluids 是否读流体
     * @return 有内容的输出位置，按物品在前、流体在后的固定顺序
     */
    public static List<Slot> outputs(TileEntity tile, IMetaTileEntity meta, boolean items, boolean fluids) {
        List<Slot> slots = new ArrayList<>();
        if (items) {
            for (MachineSlots.ItemSlot slot : MachineSlots.items(tile, true)) {
                if (slot.output() && slot.content() != null) {
                    slots.add(new Slot(slot.key(), slot.content()));
                }
            }
        }
        if (fluids) {
            addFluids(slots, tile, meta, true);
        }
        return slots;
    }

    /**
     * 读输入侧：料还剩下什么。
     *
     * <p>
     * 只给回执留现场，不参与搬运。会自动补充内容的仓（蓄水仓一类）由槽位枚举跳过，
     * 否则回执里的「输入」会永远显示满的，反而误导。
     *
     * @param tile   方块实体
     * @param meta   机器元实体
     * @param items  是否读物品
     * @param fluids 是否读流体
     * @return 有内容的输入位置，按物品在前、流体在后的固定顺序
     */
    public static List<Slot> inputs(TileEntity tile, IMetaTileEntity meta, boolean items, boolean fluids) {
        List<Slot> slots = new ArrayList<>();
        if (items) {
            for (MachineSlots.ItemSlot slot : MachineSlots.items(tile, true)) {
                if (slot.input() && slot.content() != null) {
                    slots.add(new Slot(slot.key(), slot.content()));
                }
            }
        }
        if (fluids) {
            addFluids(slots, tile, meta, false);
        }
        return slots;
    }

    /** 流体：多方块按仓，单方块按罐区间。 */
    private static void addFluids(List<Slot> slots, TileEntity tile, IMetaTileEntity meta, boolean outputSide) {
        if (meta instanceof MTEMultiBlockBase) {
            for (MachineSlots.FluidSlot slot : MachineSlots.fluids(tile, true)) {
                if (outputSide ? !slot.output() : !slot.input()) {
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
        Boolean hasInput = Reflect.boolField(meta, "hasInputFluidSlot");
        Boolean hasOutput = Reflect.boolField(meta, "hasOutputFluidSlot");
        TankLayout.Range range = outputSide ? TankLayout.output(hasInput, hasOutput, tanks.size())
            : TankLayout.input(hasInput, hasOutput, tanks.size());
        if (range.isEmpty()) {
            return;
        }
        List<Content> contents = new ArrayList<>();
        for (int index = range.start(); index < Math.min(range.end(), tanks.size()); index++) {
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

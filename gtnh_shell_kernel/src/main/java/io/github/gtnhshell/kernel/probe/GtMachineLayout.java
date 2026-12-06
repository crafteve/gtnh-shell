package io.github.gtnhshell.kernel.probe;

import net.minecraft.tileentity.TileEntity;

import gregtech.api.interfaces.metatileentity.IMetaTileEntity;
import gregtech.api.interfaces.tileentity.IGregTechTileEntity;
import gregtech.api.metatileentity.implementations.MTEBasicMachine;

/**
 * 从 GT 元实体取出槽位布局与运行状态。
 *
 * <p>
 * 唯一碰 GT 基类的类：调用方按返回是否为 null 判断「这台机器认不认得」，不认得就不该按角色拦搬运。
 */
public final class GtMachineLayout {

    private GtMachineLayout() {}

    /**
     * 一次布局快照。
     *
     * @param inputStart  输入起点
     * @param inputCount  输入槽数
     * @param outputStart 输出起点
     * @param outputCount 输出槽数
     * @param circuitSlot 电路槽下标
     * @param specialSlot 特殊槽下标
     * @param recipeMap   配方类别名，取不到为 null
     * @param progress    当前进度
     * @param maxProgress 总进度
     */
    public record Layout(int inputStart, int inputCount, int outputStart, int outputCount, int circuitSlot,
        int specialSlot, String recipeMap, int progress, int maxProgress) {}

    /**
     * 取基础机器的布局。
     *
     * @param tile 方块实体
     * @return 布局；不是 GT 基础机器时为 null
     */
    public static Layout of(TileEntity tile) {
        if (!(tile instanceof IGregTechTileEntity)) {
            return null;
        }
        IMetaTileEntity meta = ((IGregTechTileEntity) tile).getMetaTileEntity();
        if (!(meta instanceof MTEBasicMachine)) {
            return null;
        }
        MTEBasicMachine machine = (MTEBasicMachine) meta;
        return new Layout(
            machine.getInputSlot(),
            machine.mInputSlotCount,
            machine.getOutputSlot(),
            machine.mOutputItems.length,
            machine.getCircuitSlot(),
            machine.getSpecialSlotIndex(),
            recipeMapName(machine),
            machine.mProgresstime,
            machine.mMaxProgresstime);
    }

    /**
     * 取配方类别名。
     *
     * <p>
     * 配方表对象没有公开的字符串接口，优先读它自己的 unlocalizedName 字段（可能是 private），
     * 取不到退回 toString。
     *
     * @param machine 基础机器
     * @return 名字；完全取不到时为 null
     */
    private static String recipeMapName(MTEBasicMachine machine) {
        Object map = machine.getRecipeMap();
        if (map == null) {
            return null;
        }
        for (String field : new String[] { "mUnlocalizedName", "unlocalizedName", "mName" }) {
            Object value = ProbeReflect.objectField(map, field);
            if (value instanceof String && !((String) value).isEmpty()) {
                return (String) value;
            }
        }
        return String.valueOf(map);
    }
}

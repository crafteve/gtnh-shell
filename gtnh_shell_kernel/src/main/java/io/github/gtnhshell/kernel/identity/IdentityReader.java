package io.github.gtnhshell.kernel.identity;

import net.minecraft.block.Block;
import net.minecraft.inventory.IInventory;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.StatCollector;

import gregtech.api.interfaces.metatileentity.IMetaTileEntity;
import gregtech.api.interfaces.tileentity.IGregTechTileEntity;
import gregtech.api.metatileentity.implementations.MTEBasicMachine;
import gregtech.api.metatileentity.implementations.MTEMultiBlockBase;

/**
 * 从方块实体读出身份。
 *
 * <p>
 * 这是「名字现算」的唯一入口：绑定名、探针报的名字都走这里，保证两边永远说同一台机器。
 * 读不到的部分留空字符串，由调用方决定怎么显示，绝不抛异常——探针是诊断工具，不能因为
 * 一个奇怪方块就整份报告失败。
 */
public final class IdentityReader {

    /** 方块已经不存在时的身份。 */
    private static final BlockIdentity UNKNOWN = new BlockIdentity("", 0, "", "", "unknown", "none");

    private IdentityReader() {}

    /**
     * 读一个方块的身份。
     *
     * @param tile 方块实体，可为 null
     * @return 身份；方块不存在时给占位身份
     */
    public static BlockIdentity of(TileEntity tile) {
        if (tile == null) {
            return UNKNOWN;
        }
        IMetaTileEntity machine = machineOf(tile);
        String nameKey = nameKeyOf(tile, machine);
        String displayName = displayNameOf(machine, nameKey);
        return new BlockIdentity(
            blockIdOf(tile),
            tile.getBlockMetadata(),
            tile.getClass()
                .getName(),
            nameKey,
            displayName,
            tierOf(machine));
    }

    /** 占位身份，调用方在方块缺失时用。 */
    public static BlockIdentity unknown() {
        return UNKNOWN;
    }

    /**
     * 取显示名。
     *
     * <p>
     * 优先用 GT 元实体自己的本地化名——它会把等级、变体一起处理好；翻译键在 part/hatch 上经常
     * 没有对应词条，直接翻译会原样吐出键名。两者都不行才用 unknown。
     */
    private static String displayNameOf(IMetaTileEntity machine, String nameKey) {
        if (machine != null) {
            String local = machine.getLocalName();
            if (local != null && !local.isEmpty() && !local.equals(nameKey)) {
                return local;
            }
        }
        if (nameKey == null || nameKey.isEmpty()) {
            return "unknown";
        }
        String translated = StatCollector.translateToLocal(nameKey);
        return translated == null || translated.isEmpty() ? "unknown" : translated;
    }

    /** 取 GT 元实体。 */
    private static IMetaTileEntity machineOf(TileEntity tile) {
        if (tile instanceof IGregTechTileEntity) {
            return ((IGregTechTileEntity) tile).getMetaTileEntity();
        }
        return null;
    }

    /** 方块注册名，取不到给空串。 */
    private static String blockIdOf(TileEntity tile) {
        Block block = tile.getBlockType();
        if (block == null) {
            return "";
        }
        return String.valueOf(Block.blockRegistry.getNameForObject(block));
    }

    /**
     * 取显示名的翻译键。
     *
     * <p>
     * 优先用 GT 元实体自己的键；没有就退回容器名（GT 容器名本身就是键）；再没有就用方块的
     * 本地化键。三层兜底是为了让「认不出是什么机器」时至少还知道是个箱子。
     */
    private static String nameKeyOf(TileEntity tile, IMetaTileEntity machine) {
        if (machine != null) {
            String key = machine.getLocalNameKey();
            if (key != null && !key.isEmpty()) {
                return key;
            }
        }
        if (tile instanceof IInventory) {
            String inventoryName = ((IInventory) tile).getInventoryName();
            if (inventoryName != null && !inventoryName.isEmpty()) {
                return inventoryName;
            }
        }
        Block block = tile.getBlockType();
        return block == null ? "" : block.getUnlocalizedName();
    }

    /**
     * 电压等级名。
     *
     * <p>
     * 单方块取机器自身等级；多方块按能源仓累加，双仓升压会自然体现；其余方块没有等级。
     */
    private static String tierOf(IMetaTileEntity machine) {
        if (machine instanceof MTEBasicMachine) {
            return Tiers.of(((MTEBasicMachine) machine).mTier);
        }
        if (machine instanceof MTEMultiBlockBase) {
            MTEMultiBlockBase multi = (MTEMultiBlockBase) machine;
            if (multi.mEnergyHatches == null || multi.mEnergyHatches.isEmpty()) {
                return "none";
            }
            return Tiers.of(multi.getInputVoltageTier());
        }
        return "none";
    }
}

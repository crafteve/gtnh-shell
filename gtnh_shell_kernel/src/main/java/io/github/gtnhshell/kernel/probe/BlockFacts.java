package io.github.gtnhshell.kernel.probe;

import net.minecraft.inventory.IInventory;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.fluids.FluidTankInfo;
import net.minecraftforge.fluids.IFluidHandler;

import gregtech.api.interfaces.metatileentity.IMetaTileEntity;
import gregtech.api.interfaces.tileentity.IGregTechTileEntity;
import gregtech.api.metatileentity.MetaPipeEntity;
import gregtech.api.metatileentity.implementations.MTEHatch;
import gregtech.api.metatileentity.implementations.MTEMultiBlockBase;

/**
 * 方块能力判定：只回答「这个方块能不能当端点」。
 *
 * <p>
 * 端点的意思是「能装东西的地方」：物品槽位或流体罐至少要有一个真实容量。
 * 导线、管道、线缆这类只有形状没有容量的方块，即使有方块实体也不算端点。
 *
 * <p>
 * 绑定杖在把目标写进表之前问这里；以后方块探针也会复用同一套口径，避免两处判定不一致。
 */
public final class BlockFacts {

    private BlockFacts() {}

    /**
     * 取方块实体背后的 GT 元实体。
     *
     * @param tile 方块实体，可为 null
     * @return 元实体；不是 GT 方块时为 null
     */
    public static IMetaTileEntity metaOf(TileEntity tile) {
        if (tile instanceof IGregTechTileEntity) {
            return ((IGregTechTileEntity) tile).getMetaTileEntity();
        }
        return null;
    }

    /**
     * 是否是 GT 舱室。
     *
     * <p>
     * 舱室跟着它的多方块控制器走，单独绑没有意义。
     *
     * @param tile 方块实体
     * @return 是舱室时为 true
     */
    public static boolean isHatch(TileEntity tile) {
        return metaOf(tile) instanceof MTEHatch;
    }

    /**
     * 是否是导线、管道、线缆这一类只有形状的 GT 方块。
     *
     * @param tile 方块实体
     * @return 是管道族时为 true
     */
    public static boolean isPipe(TileEntity tile) {
        return metaOf(tile) instanceof MetaPipeEntity;
    }

    /**
     * 是否有真实的物品或流体容量。
     *
     * @param tile 方块实体
     * @return 至少有一个容量大于零的槽位或罐时为 true
     */
    public static boolean hasStorage(TileEntity tile) {
        return itemRoom(tile) > 0 || fluidCapacity(tile) > 0;
    }

    /**
     * 能否作为绑定端点。
     *
     * <p>
     * 控制台自己没有物品与流体槽位，会在这里被自然拒掉，不需要为它写特判。
     * 导线、管道、线缆明确排除；多方块控制器本身可能没有槽位，但它靠舱室装东西，所以放行。
     * 其余 GT 机器必须有真实容量才算端点——调试发电机这类只有「是个 GT 方块」、
     * 既没有物品槽也没有流体罐的东西不该能被绑定。
     *
     * @param tile 方块实体，可为 null
     * @return 可作为端点时为 true
     */
    public static boolean isEndpoint(TileEntity tile) {
        if (tile == null) {
            return false;
        }
        if (isPipe(tile) || isHatch(tile)) {
            return false;
        }
        IMetaTileEntity machine = metaOf(tile);
        if (machine instanceof MTEMultiBlockBase) {
            return true;
        }
        return hasStorage(tile);
    }

    /** 物品槽位数，取不到算零。 */
    private static int itemRoom(TileEntity tile) {
        if (!(tile instanceof IInventory)) {
            return 0;
        }
        try {
            return ((IInventory) tile).getSizeInventory();
        } catch (RuntimeException e) {
            return 0;
        }
    }

    /** 所有流体罐的总容量，取不到算零。 */
    private static int fluidCapacity(TileEntity tile) {
        if (!(tile instanceof IFluidHandler)) {
            return 0;
        }
        try {
            FluidTankInfo[] tanks = ((IFluidHandler) tile).getTankInfo(null);
            if (tanks == null) {
                return 0;
            }
            int total = 0;
            for (FluidTankInfo tank : tanks) {
                if (tank != null) {
                    total += tank.capacity;
                }
            }
            return total;
        } catch (RuntimeException e) {
            return 0;
        }
    }
}

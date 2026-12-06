package io.github.gtnhshell.kernel.probe;

import net.minecraft.inventory.IInventory;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.fluids.IFluidHandler;

import gregtech.api.interfaces.metatileentity.IMetaTileEntity;
import gregtech.api.interfaces.tileentity.IGregTechTileEntity;
import gregtech.api.metatileentity.implementations.MTEHatch;

/**
 * 方块能力的公共判据：有没有存储、是不是 GT 舱室。
 *
 * <p>
 * 探针与后续的绑定校验共用这一份，避免两处各写一套判断而漂移。
 */
public final class BlockFacts {

    private BlockFacts() {}

    /**
     * 判断方块有没有存储能力。
     *
     * @param tile 方块实体
     * @return 是物品容器或流体容器时为 true
     */
    public static boolean hasStorage(TileEntity tile) {
        return tile instanceof IInventory || tile instanceof IFluidHandler;
    }

    /**
     * 判断方块是不是 GT 舱室。
     *
     * @param tile 方块实体
     * @return 元实体是 MTEHatch 及其子类时为 true
     */
    public static boolean isHatch(TileEntity tile) {
        IMetaTileEntity meta = metaOf(tile);
        return meta instanceof MTEHatch;
    }

    /**
     * 取元实体。
     *
     * @param tile 方块实体
     * @return 元实体；不是 GT 方块时为 null
     */
    public static IMetaTileEntity metaOf(TileEntity tile) {
        if (!(tile instanceof IGregTechTileEntity)) {
            return null;
        }
        return ((IGregTechTileEntity) tile).getMetaTileEntity();
    }
}

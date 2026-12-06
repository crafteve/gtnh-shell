package io.github.gtnhshell.kernel.probe;

import net.minecraft.inventory.IInventory;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.fluids.IFluidHandler;

import gregtech.api.interfaces.metatileentity.IMetaTileEntity;
import gregtech.api.interfaces.tileentity.IGregTechTileEntity;
import gregtech.api.metatileentity.implementations.MTEHatch;

/**
 * 方块能力判定：只回答「这个方块能不能当端点」。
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
     * 是否自带物品或流体存储能力。
     *
     * @param tile 方块实体
     * @return 有存储能力时为 true
     */
    public static boolean hasStorage(TileEntity tile) {
        return tile instanceof IInventory || tile instanceof IFluidHandler;
    }

    /**
     * 能否作为绑定端点。
     *
     * <p>
     * 控制台自己没有物品与流体槽位，会在这里被自然拒掉，不需要为它写特判。
     *
     * @param tile 方块实体，可为 null
     * @return 可作为端点时为 true
     */
    public static boolean isEndpoint(TileEntity tile) {
        if (tile == null) {
            return false;
        }
        if (isHatch(tile)) {
            return false;
        }
        return hasStorage(tile) || metaOf(tile) != null;
    }
}

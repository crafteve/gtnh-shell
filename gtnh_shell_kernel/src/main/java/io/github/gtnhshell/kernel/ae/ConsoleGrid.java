package io.github.gtnhshell.kernel.ae;

import java.util.EnumSet;

import net.minecraft.item.ItemStack;
import net.minecraftforge.common.util.ForgeDirection;

import appeng.api.networking.IGridNode;
import appeng.api.networking.storage.IStorageGrid;
import appeng.me.GridAccessException;
import appeng.me.helpers.AENetworkProxy;
import io.github.gtnhshell.kernel.KernelMod;
import io.github.gtnhshell.kernel.console.TileConsole;

/**
 * 控制台身上的 ME 网格节点。
 *
 * <p>
 * 节点是可选能力：不接线、网络断电、控制器离线，都不影响控制台的绑定与探针；只有读 ME 库存
 * 时才需要它活跃。控制台自己不吃电（待机功耗为 0），也不占频道（不设 REQUIRE_CHANNEL）。
 *
 * <p>
 * 节点生命周期交给 {@link AENetworkProxy}：区块加载时建立、卸载或拆除时销毁，存档读写由代理
 * 自己处理。控制台只负责在正确时机把这几件事转给它。
 */
public final class ConsoleGrid {

    /** 节点在存档里的键名，代理内部使用。 */
    private static final String NBT_KEY = "consoleGrid";

    /** AE 网络代理。 */
    private final AENetworkProxy proxy;

    /**
     * 构造。
     *
     * @param tile 控制台方块实体
     */
    public ConsoleGrid(TileConsole tile) {
        this.proxy = new AENetworkProxy(tile, NBT_KEY, new ItemStack(KernelMod.console), true);
        EnumSet<ForgeDirection> sides = EnumSet.of(
            ForgeDirection.DOWN,
            ForgeDirection.UP,
            ForgeDirection.NORTH,
            ForgeDirection.SOUTH,
            ForgeDirection.WEST,
            ForgeDirection.EAST);
        this.proxy.setValidSides(sides);
        this.proxy.setIdlePowerUsage(0);
        this.proxy.setFlags();
    }

    /**
     * 代理本体，给控制台方块实体转发生命周期用。
     *
     * @return 代理
     */
    public AENetworkProxy proxy() {
        return proxy;
    }

    /**
     * 网格节点。
     *
     * @return 节点；还没建立时为 null
     */
    public IGridNode node() {
        return proxy.getNode();
    }

    /**
     * 节点是否活跃（网络在线且本机通电）。
     *
     * @return 活跃为 true
     */
    public boolean isOnline() {
        return proxy.isActive();
    }

    /**
     * 取存储网格。
     *
     * @return 存储网格；网络不可用时为 null
     */
    public IStorageGrid storage() {
        try {
            return proxy.getStorage();
        } catch (GridAccessException e) {
            return null;
        }
    }
}

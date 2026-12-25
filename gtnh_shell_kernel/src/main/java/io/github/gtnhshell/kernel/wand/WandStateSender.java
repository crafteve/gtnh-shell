package io.github.gtnhshell.kernel.wand;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import io.github.gtnhshell.kernel.console.TileConsole;
import io.github.gtnhshell.kernel.network.KernelChannel;
import io.github.gtnhshell.kernel.network.WandStateMessage;

/**
 * 服务端组绑定杖快照并发给对应玩家。
 *
 * <p>
 * 控制台未加载或实例已失效时也回一份「不可用」快照，让客户端能清掉旧的绑定数量和高亮。
 * 只从玩家自己手里的杖读取配对信息，只读绑定表，不修改世界，也不加载任何区块。
 */
public final class WandStateSender {

    private WandStateSender() {}

    /**
     * 读玩家的手持绑定杖并发送一份最新快照。
     *
     * <p>
     * 只能在服务端主线程调用。玩家拿的不是已配对的绑定杖时静默返回；控制台核对与绑定表读取都走
     * {@link WandBinder}，不重复另一套判断。
     *
     * @param player 目标玩家
     * @param stack  玩家手里的绑定杖
     */
    public static void send(EntityPlayerMP player, ItemStack stack) {
        if (player == null || stack == null) {
            return;
        }
        NBTTagCompound paired = WandBinder.pairedConsole(stack);
        if (paired == null) {
            return;
        }
        String consoleId = paired.getString(WandBinder.KEY_CONSOLE_ID);
        TileConsole console = WandBinder.resolveConsole(paired);
        WandState state;
        if (console == null) {
            state = WandState.unavailable(
                consoleId,
                paired.getInteger(WandBinder.KEY_DIM),
                paired.getInteger(WandBinder.KEY_X),
                paired.getInteger(WandBinder.KEY_Y),
                paired.getInteger(WandBinder.KEY_Z));
        } else {
            state = snapshot(console);
        }
        KernelChannel.sendToPlayer(
            player,
            new WandStateMessage(
                state.consoleId(),
                state.available(),
                state.dim(),
                state.x(),
                state.y(),
                state.z(),
                state.revision(),
                state.bindings()));
    }

    /**
     * 从已加载的控制台现做一份快照。
     *
     * @param console 已经过配对核对的控制台
     * @return 可用状态与当前绑定表的副本
     */
    static WandState snapshot(TileConsole console) {
        return new WandState(
            console.consoleId(),
            true,
            console.getWorldObj().provider.dimensionId,
            console.xCoord,
            console.yCoord,
            console.zCoord,
            console.bindings()
                .version(),
            console.bindings()
                .all());
    }
}

package io.github.gtnhshell.kernel.wand;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetHandlerPlayServer;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.github.gtnhshell.kernel.network.WandQueryMessage;

/**
 * 服务端处理客户端「刷新手上绑定杖」的请求。
 *
 * <p>
 * 只认发包玩家自己此刻手里的物品，不接受包内参数；不是已配对绑定杖就什么也不回。
 */
public class WandQueryHandler implements IMessageHandler<WandQueryMessage, IMessage> {

    /**
     * 处理一次查询请求。
     *
     * @param message 查询包
     * @param ctx     消息上下文
     * @return 总是 null，回包通过通道定向发送
     */
    @Override
    public IMessage onMessage(WandQueryMessage message, MessageContext ctx) {
        EntityPlayerMP player = ((NetHandlerPlayServer) ctx.getServerHandler()).playerEntity;
        if (player == null) {
            return null;
        }
        ItemStack held = player.getHeldItem();
        if (held == null || !(held.getItem() instanceof ItemBindingWand)) {
            return null;
        }
        NBTTagCompound paired = WandBinder.pairedConsole(held);
        if (paired == null) {
            return null;
        }
        WandStateSender.send(player, held);
        return null;
    }
}

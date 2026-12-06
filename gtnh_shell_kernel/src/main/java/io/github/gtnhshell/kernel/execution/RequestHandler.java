package io.github.gtnhshell.kernel.execution;

import net.minecraft.network.NetHandlerPlayServer;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.github.gtnhshell.kernel.network.RequestMessage;

/**
 * 请求包的接收端：只负责交给路由，不做任何判断。
 *
 * <p>
 * 原版收包在主线程上分发，所以这里天然就在主线程，可以安全地读世界。
 */
public class RequestHandler implements IMessageHandler<RequestMessage, IMessage> {

    @Override
    public IMessage onMessage(RequestMessage message, MessageContext ctx) {
        NetHandlerPlayServer handler = (NetHandlerPlayServer) ctx.getServerHandler();
        RequestRouter.handle(message, handler.playerEntity);
        return null;
    }
}

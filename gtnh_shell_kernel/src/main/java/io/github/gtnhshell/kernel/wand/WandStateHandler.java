package io.github.gtnhshell.kernel.wand;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.github.gtnhshell.kernel.network.WandStateMessage;

/**
 * 客户端收下服务端发来的绑定杖快照，放进最近快照缓存供提示与高亮读取。
 */
public class WandStateHandler implements IMessageHandler<WandStateMessage, IMessage> {

    /**
     * 处理一份快照。
     *
     * @param message 服务端发来的快照包
     * @param ctx     消息上下文
     * @return 总是 null，不回复
     */
    @Override
    public IMessage onMessage(WandStateMessage message, MessageContext ctx) {
        if (message == null) {
            return null;
        }
        WandStateCache.accept(
            new WandState(
                message.consoleId(),
                message.available(),
                message.dim(),
                message.x(),
                message.y(),
                message.z(),
                message.revision(),
                message.bindings()));
        return null;
    }
}

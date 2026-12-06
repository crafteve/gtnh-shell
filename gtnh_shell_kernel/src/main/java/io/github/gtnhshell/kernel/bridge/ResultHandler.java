package io.github.gtnhshell.kernel.bridge;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.github.gtnhshell.kernel.network.ResultMessage;

/**
 * 结果包的接收端：按请求号唤醒等待的调用线程。
 */
public class ResultHandler implements IMessageHandler<ResultMessage, IMessage> {

    @Override
    public IMessage onMessage(ResultMessage message, MessageContext ctx) {
        PendingRequests.completed(message.requestId(), message.payload());
        return null;
    }
}

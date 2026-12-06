package io.github.gtnhshell.kernel.bridge;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.github.gtnhshell.kernel.network.AcceptMessage;

/**
 * 受理回执的接收端：只把「已受理」记到等待者身上。
 */
public class AcceptHandler implements IMessageHandler<AcceptMessage, IMessage> {

    @Override
    public IMessage onMessage(AcceptMessage message, MessageContext ctx) {
        PendingRequests.accepted(message.requestId());
        return null;
    }
}

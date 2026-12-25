package io.github.gtnhshell.kernel.network;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import io.netty.buffer.ByteBuf;

/**
 * 客户端向服务端询问当前手持绑定杖的快照。
 *
 * <p>
 * 包本身不带任何参数：服务端只读这个玩家此刻手上的杖与杖上已配对的令牌，
 * 不接受客户端点名查看别人的控制台。
 */
public class WandQueryMessage implements IMessage {

    /** 反序列化用。 */
    public WandQueryMessage() {}

    @Override
    public void fromBytes(ByteBuf buf) {
        // 没有字段，长度为零。
    }

    @Override
    public void toBytes(ByteBuf buf) {
        // 没有字段，长度为零。
    }
}

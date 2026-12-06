package io.github.gtnhshell.kernel.network;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import io.netty.buffer.ByteBuf;

/**
 * 服务端发往客户端的受理回执：只说明「收到了、已排队」，不携带结果。
 *
 * <p>
 * 它的存在让客户端能区分「慢」和「丢」：收到它却没等到结果就是慢，连它都没有就是没送到。
 */
public class AcceptMessage implements IMessage {

    /** 请求号。 */
    private String requestId;

    /** 反序列化用。 */
    public AcceptMessage() {}

    /**
     * 组包。
     *
     * @param requestId 请求号
     */
    public AcceptMessage(String requestId) {
        this.requestId = requestId;
    }

    /**
     * 请求号。
     *
     * @return 请求号
     */
    public String requestId() {
        return requestId;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        requestId = ByteBufUtils.readUTF8String(buf);
    }

    @Override
    public void toBytes(ByteBuf buf) {
        ByteBufUtils.writeUTF8String(buf, requestId == null ? "" : requestId);
    }
}

package io.github.gtnhshell.kernel.network;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import io.netty.buffer.ByteBuf;

/**
 * 服务端发往客户端的最终结果：请求号加一段完整的结果 JSON。
 *
 * <p>
 * 结果是自描述的（内含 {@code state}），客户端不需要再拼装，直接交给工具层。
 */
public class ResultMessage implements IMessage {

    /** 请求号。 */
    private String requestId;

    /** 结果 JSON 文本。 */
    private String payload;

    /** 反序列化用。 */
    public ResultMessage() {}

    /**
     * 组包。
     *
     * @param requestId 请求号
     * @param payload   结果 JSON 文本
     */
    public ResultMessage(String requestId, String payload) {
        this.requestId = requestId;
        this.payload = payload;
    }

    /**
     * 请求号。
     *
     * @return 请求号
     */
    public String requestId() {
        return requestId;
    }

    /**
     * 结果 JSON 文本。
     *
     * @return 结果文本
     */
    public String payload() {
        return payload;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        requestId = ByteBufUtils.readUTF8String(buf);
        payload = ByteBufUtils.readUTF8String(buf);
    }

    @Override
    public void toBytes(ByteBuf buf) {
        ByteBufUtils.writeUTF8String(buf, requestId == null ? "" : requestId);
        ByteBufUtils.writeUTF8String(buf, payload == null ? "" : payload);
    }
}

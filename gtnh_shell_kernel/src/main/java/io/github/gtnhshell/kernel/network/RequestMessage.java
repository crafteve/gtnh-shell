package io.github.gtnhshell.kernel.network;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import io.netty.buffer.ByteBuf;

/**
 * 客户端发往服务端的请求包：版本、请求号、操作码与参数。
 *
 * <p>
 * 参数是一段 JSON 文本，具体字段由 {@code RequestRouter} 按操作码解析与校验；
 * 这个类只负责搬运字节，不做任何判断。
 */
public class RequestMessage implements IMessage {

    /** 协议版本。 */
    private int version;

    /** 请求号，客户端生成，同样是工单号。 */
    private String requestId;

    /** 操作码。 */
    private int op;

    /** 参数 JSON 文本。 */
    private String args;

    /** 反序列化用。 */
    public RequestMessage() {}

    /**
     * 组包。
     *
     * @param version   协议版本
     * @param requestId 请求号
     * @param op        操作码
     * @param args      参数 JSON 文本
     */
    public RequestMessage(int version, String requestId, int op, String args) {
        this.version = version;
        this.requestId = requestId;
        this.op = op;
        this.args = args;
    }

    /**
     * 协议版本。
     *
     * @return 版本号
     */
    public int version() {
        return version;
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
     * 操作码。
     *
     * @return 操作码
     */
    public int op() {
        return op;
    }

    /**
     * 参数 JSON 文本。
     *
     * @return 参数文本
     */
    public String args() {
        return args;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        version = buf.readInt();
        requestId = ByteBufUtils.readUTF8String(buf);
        op = buf.readInt();
        args = ByteBufUtils.readUTF8String(buf);
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(version);
        ByteBufUtils.writeUTF8String(buf, requestId == null ? "" : requestId);
        buf.writeInt(op);
        ByteBufUtils.writeUTF8String(buf, args == null ? "" : args);
    }
}

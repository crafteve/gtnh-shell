package io.github.gtnhshell.kernel.network;

import java.util.ArrayList;
import java.util.List;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import io.github.gtnhshell.kernel.console.Binding;
import io.github.gtnhshell.kernel.console.BindingTable;
import io.netty.buffer.ByteBuf;

/**
 * 服务端发往客户端的绑定杖快照：配对控制台的位置、可用状态、绑定表版本与全部绑定。
 *
 * <p>
 * 只是数据搬运，不判断控制台是否有效；有效期判断在服务端组包前完成，客户端收到后原样放进缓存。
 */
public class WandStateMessage implements IMessage {

    /** 配对控制台的令牌。 */
    private String consoleId;

    /** 控制台此刻是否可用。 */
    private boolean available;

    /** 控制台所在维度与坐标。 */
    private int dim;

    private int x;

    private int y;

    private int z;

    /** 绑定表版本号。 */
    private int revision;

    /** 全部绑定。 */
    private List<Binding> bindings = new ArrayList<>();

    /** 反序列化用。 */
    public WandStateMessage() {}

    /**
     * 组包。
     *
     * @param consoleId 配对控制台的令牌
     * @param available 控制台是否可用
     * @param dim       控制台维度 id
     * @param x         控制台坐标 x
     * @param y         控制台坐标 y
     * @param z         控制台坐标 z
     * @param revision  绑定表版本号
     * @param bindings  全部绑定
     */
    public WandStateMessage(String consoleId, boolean available, int dim, int x, int y, int z, int revision,
        List<Binding> bindings) {
        this.consoleId = consoleId;
        this.available = available;
        this.dim = dim;
        this.x = x;
        this.y = y;
        this.z = z;
        this.revision = revision;
        this.bindings = bindings == null ? new ArrayList<>() : new ArrayList<>(bindings);
    }

    /**
     * 配对控制台的令牌。
     *
     * @return 控制台令牌
     */
    public String consoleId() {
        return consoleId;
    }

    /**
     * 控制台此刻是否可用。
     *
     * @return 可用时为 true
     */
    public boolean available() {
        return available;
    }

    /**
     * 控制台所在维度。
     *
     * @return 维度 id
     */
    public int dim() {
        return dim;
    }

    /**
     * 控制台坐标 x。
     *
     * @return 坐标 x
     */
    public int x() {
        return x;
    }

    /**
     * 控制台坐标 y。
     *
     * @return 坐标 y
     */
    public int y() {
        return y;
    }

    /**
     * 控制台坐标 z。
     *
     * @return 坐标 z
     */
    public int z() {
        return z;
    }

    /**
     * 绑定表版本号。
     *
     * @return 版本号
     */
    public int revision() {
        return revision;
    }

    /**
     * 全部绑定。
     *
     * @return 按插入顺序排列的绑定列表
     */
    public List<Binding> bindings() {
        return bindings;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        consoleId = ByteBufUtils.readUTF8String(buf);
        available = buf.readBoolean();
        dim = buf.readInt();
        x = buf.readInt();
        y = buf.readInt();
        z = buf.readInt();
        revision = buf.readInt();
        int count = buf.readInt();
        if (count < 0 || count > BindingTable.MAX_BINDINGS) {
            throw new IllegalArgumentException("绑定杖快照的绑定数量超出上限：" + count);
        }
        List<Binding> read = new ArrayList<>(count);
        for (int index = 0; index < count; index++) {
            String id = ByteBufUtils.readUTF8String(buf);
            int bindingDim = buf.readInt();
            int bindingX = buf.readInt();
            int bindingY = buf.readInt();
            int bindingZ = buf.readInt();
            read.add(new Binding(id, bindingDim, bindingX, bindingY, bindingZ));
        }
        bindings = read;
    }

    @Override
    public void toBytes(ByteBuf buf) {
        ByteBufUtils.writeUTF8String(buf, consoleId == null ? "" : consoleId);
        buf.writeBoolean(available);
        buf.writeInt(dim);
        buf.writeInt(x);
        buf.writeInt(y);
        buf.writeInt(z);
        buf.writeInt(revision);
        List<Binding> list = bindings == null ? List.of() : bindings;
        buf.writeInt(list.size());
        for (Binding binding : list) {
            ByteBufUtils.writeUTF8String(buf, binding.id() == null ? "" : binding.id());
            buf.writeInt(binding.dim());
            buf.writeInt(binding.x());
            buf.writeInt(binding.y());
            buf.writeInt(binding.z());
        }
    }
}

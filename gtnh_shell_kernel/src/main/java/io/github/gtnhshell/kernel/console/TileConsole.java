package io.github.gtnhshell.kernel.console;

import java.util.UUID;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;

import io.github.gtnhshell.kernel.KernelMod;

/**
 * 控制台方块实体：绑定表的唯一权威副本。
 *
 * <p>
 * 三件事：身份令牌（存 NBT，跟着方块走）、绑定表、以及在两者变化时既落盘又把方块标记为需要同步。
 * 所有改表动作都必须走这里的方法，这样「改了表却忘了落盘或忘了同步」在结构上不可能发生。
 *
 * <p>
 * 数据有两个去向，读也有两个来源，日志里用 {@code source} 区分：
 * {@code save} 是区块存档（{@code writeToNBT} / {@code readFromNBT}），
 * {@code sync} 是下发给客户端的描述包（{@code getDescriptionPacket} / {@code onDataPacket}）。
 */
public class TileConsole extends TileEntity {

    /** 令牌在 NBT 里的键名。 */
    public static final String KEY_ID = "consoleId";

    /** 描述包版本号，字段含义变化时加一。 */
    private static final int DESCRIPTION_VERSION = 1;

    /** 控制台身份令牌。 */
    private String consoleId = "";

    /** 绑定表。 */
    private final BindingTable bindings = new BindingTable();

    /**
     * 控制台身份令牌，首次访问时生成并存档。
     *
     * @return 非空令牌
     */
    public String consoleId() {
        if (consoleId == null || consoleId.isEmpty()) {
            consoleId = UUID.randomUUID()
                .toString();
            markDirty();
        }
        return consoleId;
    }

    /**
     * 令牌的短形式，用于聊天与物品提示，取前八位。
     *
     * @param consoleId 完整令牌
     * @return 短令牌
     */
    public static String shortToken(String consoleId) {
        if (consoleId == null) {
            return "";
        }
        return consoleId.length() <= 8 ? consoleId : consoleId.substring(0, 8);
    }

    /**
     * 绑定表，只读使用。
     *
     * @return 绑定表
     */
    public BindingTable bindings() {
        return bindings;
    }

    /**
     * 新增一条绑定并落盘、通知客户端。
     *
     * @param binding 绑定
     * @return 真正加进去时为 true
     */
    public boolean addBinding(Binding binding) {
        if (!bindings.add(binding)) {
            return false;
        }
        KernelMod.LOG.info(
            "[bind] add {} te={} at {},{},{} total={}",
            binding.name(),
            System.identityHashCode(this),
            xCoord,
            yCoord,
            zCoord,
            bindings.size());
        changed();
        return true;
    }

    /**
     * 按坐标删除绑定并落盘、通知客户端。
     *
     * @param dim 维度 id
     * @param x   方块坐标
     * @param y   方块坐标
     * @param z   方块坐标
     * @return 被删除的绑定；本来就没有时为 null
     */
    public Binding removeBinding(int dim, int x, int y, int z) {
        Binding removed = bindings.removeAt(dim, x, y, z);
        if (removed != null) {
            KernelMod.LOG.info(
                "[bind] remove {} te={} total={}",
                removed.name(),
                System.identityHashCode(this),
                bindings.size());
            changed();
        }
        return removed;
    }

    /**
     * 在基名之后分配一个空闲序号。
     *
     * @param base 基名
     * @return 未被占用的名字
     */
    public String allocateName(String base) {
        return bindings.allocate(base);
    }

    @Override
    public void validate() {
        super.validate();
        registerIfServer();
    }

    @Override
    public void invalidate() {
        ConsoleRegistry.unregister(this);
        super.invalidate();
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        writePayload(tag, "save");
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        readPayload(tag, "save");
    }

    @Override
    public Packet getDescriptionPacket() {
        NBTTagCompound tag = new NBTTagCompound();
        writePayload(tag, "sync");
        return new S35PacketUpdateTileEntity(xCoord, yCoord, zCoord, DESCRIPTION_VERSION, tag);
    }

    @Override
    public void onDataPacket(NetworkManager net, S35PacketUpdateTileEntity packet) {
        NBTTagCompound tag = packet.func_148857_g();
        if (tag != null) {
            readPayload(tag, "sync");
        }
    }

    /**
     * 令牌与表写进 NBT。
     *
     * @param tag    目标
     * @param source 去向：save 为区块存档，sync 为描述包
     */
    private void writePayload(NBTTagCompound tag, String source) {
        tag.setString(KEY_ID, consoleId());
        BindingNbt.write(bindings, tag);
        KernelMod.LOG.info(
            "[bind] write {} side={} te={} at {},{},{} total={}",
            source,
            worldObj != null && worldObj.isRemote,
            System.identityHashCode(this),
            xCoord,
            yCoord,
            zCoord,
            bindings.size());
    }

    /**
     * 从 NBT 读回令牌与表。
     *
     * @param tag    来源
     * @param source 来源类型：save 为区块存档，sync 为描述包
     */
    private void readPayload(NBTTagCompound tag, String source) {
        String stored = tag.getString(KEY_ID);
        if (stored != null && !stored.isEmpty()) {
            consoleId = stored;
        }
        BindingNbt.read(bindings, tag);
        KernelMod.LOG.info(
            "[bind] read {} side={} te={} at {},{},{} has={} total={}",
            source,
            worldObj != null && worldObj.isRemote,
            System.identityHashCode(this),
            xCoord,
            yCoord,
            zCoord,
            tag.hasKey(BindingNbt.KEY_BINDINGS, 9),
            bindings.size());
        registerIfServer();
    }

    /**
     * 只在服务端登记令牌索引。
     *
     * <p>
     * 单机时客户端与服务端跑在同一个 JVM 里，静态索引是两边共用的；若客户端也登记，
     * 它会用同一个令牌把服务端的条目顶掉，之后按令牌找回来的就不是世界里那个会存档的实例。
     */
    private void registerIfServer() {
        if (worldObj != null && !worldObj.isRemote) {
            ConsoleRegistry.register(this);
        }
    }

    /** 表变了：落盘，并在服务端通知客户端重新下发描述包。 */
    private void changed() {
        markDirty();
        if (worldObj != null && !worldObj.isRemote) {
            worldObj.markBlockForUpdate(xCoord, yCoord, zCoord);
        }
    }
}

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
 * 客户端也会有一份同样的方块实体：区块数据本来就带方块实体 NBT，表跟着区块一起到；
 * 服务端改表后再由原版描述包增量推送。整条链路不需要任何自定义网络包。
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
        KernelMod.LOG
            .info("[bind] add {} total={} at {},{},{}", binding.name(), bindings.size(), xCoord, yCoord, zCoord);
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
            KernelMod.LOG.info("[bind] remove {} total={}", removed.name(), bindings.size());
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
        ConsoleRegistry.register(this);
    }

    @Override
    public void invalidate() {
        ConsoleRegistry.unregister(this);
        super.invalidate();
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        writePayload(tag);
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        readPayload(tag);
    }

    @Override
    public Packet getDescriptionPacket() {
        NBTTagCompound tag = new NBTTagCompound();
        writePayload(tag);
        return new S35PacketUpdateTileEntity(xCoord, yCoord, zCoord, DESCRIPTION_VERSION, tag);
    }

    @Override
    public void onDataPacket(NetworkManager net, S35PacketUpdateTileEntity packet) {
        NBTTagCompound tag = packet.func_148857_g();
        if (tag != null) {
            readPayload(tag);
        }
    }

    /** 令牌与表写进 NBT，存档与描述包共用同一份。 */
    private void writePayload(NBTTagCompound tag) {
        tag.setString(KEY_ID, consoleId());
        BindingNbt.write(bindings, tag);
        KernelMod.LOG.info("[bind] write side={} total={}", worldObj != null && worldObj.isRemote, bindings.size());
    }

    /** 从 NBT 读回令牌与表。 */
    private void readPayload(NBTTagCompound tag) {
        String stored = tag.getString(KEY_ID);
        if (stored != null && !stored.isEmpty()) {
            consoleId = stored;
        }
        BindingNbt.read(bindings, tag);
        KernelMod.LOG.info(
            "[bind] read side={} has={} total={}",
            worldObj != null && worldObj.isRemote,
            tag.hasKey(BindingNbt.KEY_BINDINGS, 9),
            bindings.size());
        if (worldObj != null) {
            // 读档后令牌才确定，补登记一次，避免方块实体先被登记成临时令牌。
            ConsoleRegistry.register(this);
        }
    }

    /**
     * 只在服务端登记令牌索引。
     *
     * <p>
     * 单机时客户端与服务端跑在同一个 JVM 里，静态索引是两边共用的；若客户端也登记，
     * 它会用同一个令牌把服务端的条目顶掉，之后所有改表动作都落到客户端那份副本上，
     * 表现出来就是「绑定当时能看见，存档里永远是空的」。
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

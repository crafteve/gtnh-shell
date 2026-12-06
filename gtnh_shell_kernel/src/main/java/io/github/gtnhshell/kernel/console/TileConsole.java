package io.github.gtnhshell.kernel.console;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;

/**
 * 控制台方块实体：持有身份令牌、绑定表与变更记录。
 *
 * <p>
 * 令牌是控制台的执行身份，存 NBT、跟着方块走；调用方用它指定「用哪个控制台执行」。
 * 绑定表同样存 NBT，拆走能带走。客户端靠描述包拿到副本，用于手持高亮。
 */
public class TileConsole extends TileEntity {

    /** 变更记录保留条数。 */
    private static final int MAX_CHANGES = 64;

    /** 控制台身份令牌，首次访问时生成。 */
    private String consoleId = "";

    /** 名字到绑定。 */
    private final Map<String, Binding> bindings = new LinkedHashMap<>();

    /** 每次绑定表变化加一。 */
    private int revision;

    /** 最近变更。 */
    private final Deque<Change> changes = new ArrayDeque<>();

    /**
     * 一条变更。
     *
     * @param name    名字
     * @param removed 是否删除
     */
    public record Change(String name, boolean removed) {}

    /**
     * 控制台身份令牌。调用方用它指定「用哪个控制台执行」。
     *
     * @return 非空 ID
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
     * 全部绑定。
     *
     * @return 只读视图
     */
    public Collection<Binding> bindings() {
        return java.util.Collections.unmodifiableCollection(bindings.values());
    }

    /**
     * 按名字取绑定。
     *
     * @param name 名字
     * @return 绑定；不存在为 null
     */
    public Binding find(String name) {
        return bindings.get(name);
    }

    /**
     * 当前版本号。
     *
     * @return 版本号
     */
    public int revision() {
        return revision;
    }

    /**
     * 取某个版本之后的变更；版本太旧时返回 null，调用方改发全量。
     *
     * @param sinceRevision 客户端已知版本
     * @return 变更列表；无法增量时为 null
     */
    public List<Change> changesSince(int sinceRevision) {
        if (sinceRevision == revision) {
            return new ArrayList<>();
        }
        if (changes.isEmpty()) {
            return null;
        }
        int oldest = revision - changes.size();
        if (sinceRevision < oldest) {
            return null;
        }
        List<Change> result = new ArrayList<>();
        int skip = sinceRevision - oldest;
        int index = 0;
        for (Change change : changes) {
            if (index++ >= skip) {
                result.add(change);
            }
        }
        return result;
    }

    /**
     * 新增或替换一条绑定。
     *
     * @param binding 绑定
     */
    public void put(Binding binding) {
        bindings.put(binding.name(), binding);
        record(binding.name(), false);
        markDirty();
        syncToClients();
    }

    /**
     * 按名字删除。
     *
     * @param name 名字
     * @return 删掉了为 true
     */
    public boolean remove(String name) {
        if (bindings.remove(name) == null) {
            return false;
        }
        record(name, true);
        markDirty();
        syncToClients();
        return true;
    }

    /**
     * 按坐标查已有的名字。
     *
     * @param dim 维度
     * @param x   坐标
     * @param y   坐标
     * @param z   坐标
     * @return 名字；没绑过为 null
     */
    public String nameAt(int dim, int x, int y, int z) {
        for (Binding binding : bindings.values()) {
            if (binding.dim() == dim && binding.x() == x && binding.y() == y && binding.z() == z) {
                return binding.name();
            }
        }
        return null;
    }

    /** 把绑定表推给附近客户端，供手持高亮用。 */
    public void syncToClients() {
        if (worldObj != null && !worldObj.isRemote) {
            worldObj.markBlockForUpdate(xCoord, yCoord, zCoord);
        }
    }

    /** 记一次变更并推进版本。 */
    private void record(String name, boolean removed) {
        revision++;
        changes.addLast(new Change(name, removed));
        while (changes.size() > MAX_CHANGES) {
            changes.removeFirst();
        }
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
    public Packet getDescriptionPacket() {
        NBTTagCompound tag = new NBTTagCompound();
        writeToNBT(tag);
        return new S35PacketUpdateTileEntity(xCoord, yCoord, zCoord, 1, tag);
    }

    @Override
    public void onDataPacket(NetworkManager net, S35PacketUpdateTileEntity packet) {
        readFromNBT(packet.func_148857_g());
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        tag.setString("consoleId", consoleId());
        tag.setInteger("revision", revision);
        NBTTagList list = new NBTTagList();
        for (Binding binding : bindings.values()) {
            NBTTagCompound entry = new NBTTagCompound();
            binding.writeTo(entry);
            list.appendTag(entry);
        }
        tag.setTag("bindings", list);
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        consoleId = tag.getString("consoleId");
        revision = tag.getInteger("revision");
        bindings.clear();
        NBTTagList list = tag.getTagList("bindings", 10);
        for (int index = 0; index < list.tagCount(); index++) {
            Binding binding = Binding.readFrom(list.getCompoundTagAt(index));
            if (binding.name() != null && !binding.name()
                .isEmpty()) {
                bindings.put(binding.name(), binding);
            }
        }
        changes.clear();
    }
}

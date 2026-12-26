package io.github.gtnhshell.kernel.console;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import appeng.api.networking.IGridNode;
import appeng.api.util.AECableType;
import appeng.api.util.DimensionalCoord;
import appeng.me.helpers.AENetworkProxy;
import appeng.me.helpers.IGridProxyable;
import io.github.gtnhshell.kernel.KernelMod;
import io.github.gtnhshell.kernel.ae.ConsoleGrid;
import io.github.gtnhshell.kernel.identity.BlockIdentity;
import io.github.gtnhshell.kernel.identity.IdentityReader;
import io.github.gtnhshell.kernel.identity.NameBuilder;
import io.github.gtnhshell.kernel.world.WorldFinder;

/**
 * 控制台方块实体：绑定表的唯一权威副本。
 *
 * <p>
 * 三件事：身份令牌（存 NBT，跟着方块走）、绑定表、以及在两者变化时既落盘又把方块标记为需要同步。
 * 所有改表动作都必须走这里的方法，这样「改了表却忘了落盘或忘了同步」在结构上不可能发生。
 *
 * <p>
 * 表里只存 id 与坐标，名字在每次读取时由目标方块的当前身份现算，所以机器升级、改名、
 * 被换成别的机器之后，列表里的名字自然是新的，不会出现「名字和实际不符」。
 *
 * <p>
 * 客户端也会有一份同样的方块实体：区块数据本来就带方块实体 NBT，表跟着区块一起到；
 * 服务端改表后再由原版描述包增量推送。整条链路不需要任何自定义网络包。
 */
public class TileConsole extends TileEntity implements IGridProxyable {

    /** 令牌在 NBT 里的键名。 */
    public static final String KEY_ID = "consoleId";

    /** 描述包版本号，字段含义变化时加一。 */
    private static final int DESCRIPTION_VERSION = 2;

    /** 控制台身份令牌。 */
    private String consoleId = "";

    /** 绑定表。 */
    private final BindingTable bindings = new BindingTable();

    /** ME 网格节点，首次需要时创建；它是可选能力，不接线也不影响其余功能。 */
    private ConsoleGrid grid;

    /** 是否已经在首个 tick 把节点标记为就绪。 */
    private boolean gridReady;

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
            changed();
        }
        return removed;
    }

    /**
     * 按插入顺序返回带名字的全部绑定。
     *
     * <p>
     * 名字是现算的：逐个世界坐标取当前方块的身份，再统一编号。方块已经不在的条目照样
     * 出现，名字里的基名是 unknown——让调用方看得见「这里曾经绑过、现在没了」，而不是无声消失。
     * 名字按当前配方表与有效供电档位生成，完整身份随条目一起交给输出层。
     *
     * @return 带名字的绑定列表；目标世界或区块未加载时名字为 unknown
     */
    public List<NamedBinding> namedBindings() {
        List<Binding> all = bindings.all();
        List<BlockIdentity> identities = new ArrayList<>(all.size());
        for (Binding binding : all) {
            identities.add(identityAt(binding));
        }
        List<String> names = NameBuilder.assign(identities);
        List<NamedBinding> result = new ArrayList<>(all.size());
        for (int index = 0; index < all.size(); index++) {
            Binding binding = all.get(index);
            result.add(
                new NamedBinding(
                    binding.id(),
                    names.get(index),
                    identities.get(index),
                    binding.dim(),
                    binding.x(),
                    binding.y(),
                    binding.z()));
        }
        return result;
    }

    /**
     * 取单条绑定的当前名字，用于聊天回执。
     *
     * @param binding 绑定
     * @return 名字；查不到时退回绑定 id
     */
    public String nameOf(Binding binding) {
        if (binding == null) {
            return "";
        }
        for (NamedBinding named : namedBindings()) {
            if (named.id()
                .equals(binding.id())) {
                return named.name();
            }
        }
        return binding.id();
    }

    /** 取一条绑定指向的方块身份；方块不在、目标世界或区块未加载都给占位。 */
    private BlockIdentity identityAt(Binding binding) {
        World world = targetWorld(binding.dim());
        if (world == null || !world.blockExists(binding.x(), binding.y(), binding.z())) {
            return IdentityReader.unknown();
        }
        return IdentityReader.of(world.getTileEntity(binding.x(), binding.y(), binding.z()));
    }

    /**
     * 取一条绑定所在维度的世界。
     *
     * <p>
     * 服务端按绑定维度找已经加载世界，区块是否加载由调用方另行检查。客户端只持有当前世界的数据，
     * 不在这里访问服务端世界列表；控制台的跨维度显示由绑定杖快照同步负责。
     *
     * @param dim 绑定记录里的维度 id
     * @return 对应的世界；客户端上不是当前维度或服务端没有加载时为 null
     */
    private World targetWorld(int dim) {
        World world = worldObj;
        if (world == null || world.provider == null) {
            return null;
        }
        if (world.provider.dimensionId == dim) {
            return world;
        }
        return world.isRemote ? null : WorldFinder.find(dim);
    }

    /**
     * ME 网格节点。
     *
     * @return 节点包装
     */
    public ConsoleGrid grid() {
        if (grid == null) {
            grid = new ConsoleGrid(this);
        }
        return grid;
    }

    /**
     * 邻居变化时让 AE 网络重新评估连接。
     *
     * <p>
     * 线缆接上或拆掉不会自动通知节点，必须由方块显式转达。
     */
    public void updateGridState() {
        if (grid == null) {
            return;
        }
        IGridNode node = grid.node();
        if (node != null) {
            node.updateState();
        }
    }

    /**
     * 首个 tick 把节点标记为就绪。
     *
     * <p>
     * AE 的代理要等区块加载完才能真正参与网络；只调 validate 不够，节点会一直处于未就绪状态，
     * 线缆就不会连过来。
     */
    @Override
    public void updateEntity() {
        super.updateEntity();
        if (gridReady || worldObj == null) {
            return;
        }
        gridReady = true;
        ConsoleGrid current = grid();
        current.proxy()
            .onReady();
        IGridNode node = current.node();
        if (node != null) {
            node.updateState();
        }
        if (!worldObj.isRemote) {
            KernelMod.LOG
                .info("[grid] 控制台 {},{},{} 就绪：节点={}，在线={}", xCoord, yCoord, zCoord, node != null, current.isOnline());
        }
    }

    @Override
    public AENetworkProxy getProxy() {
        return grid().proxy();
    }

    @Override
    public DimensionalCoord getLocation() {
        return new DimensionalCoord(this);
    }

    @Override
    public void gridChanged() {
        // 网络状态变化不需要额外处理；读取时现查。
    }

    @Override
    public IGridNode getGridNode(ForgeDirection direction) {
        return grid().node();
    }

    @Override
    public AECableType getCableConnectionType(ForgeDirection direction) {
        return AECableType.SMART;
    }

    @Override
    public void securityBreak() {
        // 控制台不持有网络权限，被安全终端踢下线时无需额外动作。
    }

    @Override
    public void validate() {
        super.validate();
        registerIfServer();
        grid().proxy()
            .validate();
    }

    @Override
    public void onChunkUnload() {
        // 区块卸载时原版只调 onChunkUnload，不会调 invalidate，这里必须自己注销。
        ConsoleRegistry.unregister(this);
        if (grid != null) {
            grid.proxy()
                .onChunkUnload();
        }
        super.onChunkUnload();
    }

    @Override
    public void invalidate() {
        ConsoleRegistry.unregister(this);
        if (grid != null) {
            grid.proxy()
                .invalidate();
        }
        super.invalidate();
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        writePayload(tag);
        if (grid != null) {
            grid.proxy()
                .writeToNBT(tag);
        }
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        readPayload(tag);
        grid().proxy()
            .readFromNBT(tag);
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
    }

    /** 从 NBT 读回令牌与表。 */
    private void readPayload(NBTTagCompound tag) {
        String stored = tag.getString(KEY_ID);
        if (stored != null && !stored.isEmpty()) {
            consoleId = stored;
        }
        BindingNbt.read(bindings, tag);
        // 读档后令牌才确定，补登记一次，避免方块实体先被登记成临时令牌。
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

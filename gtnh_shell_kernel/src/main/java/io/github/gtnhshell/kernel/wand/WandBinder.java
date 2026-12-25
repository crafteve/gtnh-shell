package io.github.gtnhshell.kernel.wand;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.world.World;

import io.github.gtnhshell.kernel.console.Binding;
import io.github.gtnhshell.kernel.console.ConsoleRegistry;
import io.github.gtnhshell.kernel.console.TileConsole;
import io.github.gtnhshell.kernel.probe.BlockFacts;

/**
 * 绑定杖的服务端动作：配对控制台、绑定目标、解绑目标。
 *
 * <p>
 * 所有判断都在服务端做——客户端不知道服务端会不会拒绝，所以它连文案都不发，只在成功路径之外保持沉默。
 * 每条回执都发可翻译组件，让中文客户端看到中文、英文客户端看到英文。
 */
public final class WandBinder {

    /** 杖上存配对信息的子标签。 */
    private static final String TAG_CONSOLE = "console";

    /** 令牌。 */
    public static final String KEY_CONSOLE_ID = "consoleId";

    /** 控制台所在维度。 */
    public static final String KEY_DIM = "dim";

    /** 控制台坐标 x。 */
    public static final String KEY_X = "x";

    /** 控制台坐标 y。 */
    public static final String KEY_Y = "y";

    /** 控制台坐标 z。 */
    public static final String KEY_Z = "z";

    private WandBinder() {}

    /**
     * 执行一次右键：潜行管控制台配对，否则管目标绑定与解绑。
     *
     * @param stack  杖
     * @param player 玩家
     * @param world  世界
     * @param x      指到的方块坐标
     * @param y      指到的方块坐标
     * @param z      指到的方块坐标
     */
    public static void act(ItemStack stack, EntityPlayer player, World world, int x, int y, int z) {
        if (player.isSneaking()) {
            pair(stack, player, world, x, y, z);
        } else {
            toggle(stack, player, world, x, y, z);
        }
    }

    /**
     * 取杖上存的配对信息。
     *
     * @param stack 杖
     * @return 配对信息；没配对时为 null
     */
    public static NBTTagCompound pairedConsole(ItemStack stack) {
        if (stack == null || stack.getTagCompound() == null) {
            return null;
        }
        NBTTagCompound root = stack.getTagCompound();
        if (!root.hasKey(TAG_CONSOLE, 10)) {
            return null;
        }
        NBTTagCompound tag = root.getCompoundTag(TAG_CONSOLE);
        return tag.hasKey(KEY_CONSOLE_ID) ? tag : null;
    }

    /** 潜行右键：把这个控制台的令牌覆盖写进杖。 */
    private static void pair(ItemStack stack, EntityPlayer player, World world, int x, int y, int z) {
        TileEntity tile = world.getTileEntity(x, y, z);
        if (!(tile instanceof TileConsole)) {
            return;
        }
        TileConsole console = (TileConsole) tile;
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString(KEY_CONSOLE_ID, console.consoleId());
        tag.setInteger(KEY_DIM, world.provider.dimensionId);
        tag.setInteger(KEY_X, x);
        tag.setInteger(KEY_Y, y);
        tag.setInteger(KEY_Z, z);
        NBTTagCompound root = stack.getTagCompound();
        if (root == null) {
            root = new NBTTagCompound();
            stack.setTagCompound(root);
        }
        root.setTag(TAG_CONSOLE, tag);
        syncInventory(player);
        say(player, "gtnh_shell_kernel.msg.paired", TileConsole.shortToken(console.consoleId()));
        updateWandState(player, stack);
    }

    /** 右键：目标已在表里就解绑，不在就绑定。 */
    private static void toggle(ItemStack stack, EntityPlayer player, World world, int x, int y, int z) {
        NBTTagCompound paired = pairedConsole(stack);
        if (paired == null) {
            say(player, "gtnh_shell_kernel.msg.noConsole");
            return;
        }
        TileConsole console = resolveConsole(paired);
        if (console == null) {
            say(player, "gtnh_shell_kernel.msg.consoleMissing");
            return;
        }
        int dim = world.provider.dimensionId;
        Binding existing = console.bindings()
            .at(dim, x, y, z);
        if (existing != null) {
            String name = console.nameOf(existing);
            console.removeBinding(dim, x, y, z);
            say(player, "gtnh_shell_kernel.msg.unbound", name);
            updateWandState(player, stack);
            return;
        }
        TileEntity tile = world.getTileEntity(x, y, z);
        if (!BlockFacts.isEndpoint(tile)) {
            say(player, "gtnh_shell_kernel.msg.badTarget");
            return;
        }
        if (console.bindings()
            .isFull()) {
            say(player, "gtnh_shell_kernel.msg.full");
            return;
        }
        Binding binding = new Binding(Binding.newId(), dim, x, y, z);
        if (!console.addBinding(binding)) {
            say(player, "gtnh_shell_kernel.msg.full");
            return;
        }
        say(player, "gtnh_shell_kernel.msg.bound", console.nameOf(binding));
        updateWandState(player, stack);
    }

    /**
     * 按杖上的配对信息找当前仍有效的控制台。
     *
     * @param paired 杖上保存的配对信息，可为 null
     * @return 配对维度、坐标上现役的控制台；对不上或未加载时为 null
     */
    static TileConsole resolveConsole(NBTTagCompound paired) {
        if (paired == null) {
            return null;
        }
        return liveConsole(paired, ConsoleRegistry.find(paired.getString(KEY_CONSOLE_ID)));
    }

    /**
     * 确认索引里那个实例仍是配对维度、配对坐标上现役的那一个。
     *
     * <p>
     * 令牌索引只是缓存：区块卸载时原版调的是 onChunkUnload，若某条路径漏了注销，
     * 索引里就会留下一个已经不属于世界的旧对象，改在它身上的数据永远进不了存档。
     * 所以拿到实例后，先在它自己的世界里核对配对维度与坐标，再按坐标问那个世界一次，
     * 只有拿到同一个对象才继续。玩家当前站在哪个维度不参与判断——跨维度时控制台仍在自己的世界里。
     *
     * @param paired 杖上存的配对信息
     * @param found  索引查到的实例，可为 null
     * @return 配对维度里现役的那个控制台；对不上时为 null
     */
    private static TileConsole liveConsole(NBTTagCompound paired, TileConsole found) {
        if (found == null) {
            return null;
        }
        World world = found.getWorldObj();
        if (world == null || world.isRemote || world.provider == null) {
            return null;
        }
        int dim = paired.getInteger(KEY_DIM);
        int x = paired.getInteger(KEY_X);
        int y = paired.getInteger(KEY_Y);
        int z = paired.getInteger(KEY_Z);
        if (world.provider.dimensionId != dim || found.xCoord != x || found.yCoord != y || found.zCoord != z) {
            return null;
        }
        if (!world.blockExists(x, y, z)) {
            return null;
        }
        TileEntity tile = world.getTileEntity(x, y, z);
        return tile == found ? found : null;
    }

    /** 服务端改了手持物品的 NBT，要显式推一次，否则客户端看到的还是旧的那份。 */
    private static void syncInventory(EntityPlayer player) {
        if (player instanceof EntityPlayerMP) {
            ((EntityPlayerMP) player).inventoryContainer.detectAndSendChanges();
        }
    }

    /** 绑定表变了就主动把最新快照推给操作者，物品提示里的数量无需等下一次轮询。 */
    private static void updateWandState(EntityPlayer player, ItemStack stack) {
        if (player instanceof EntityPlayerMP) {
            WandStateSender.send((EntityPlayerMP) player, stack);
        }
    }

    /** 发一条可翻译回执；字符串参数包成组件，否则会被当成翻译键。 */
    private static void say(EntityPlayer player, String key, Object... args) {
        Object[] wrapped = new Object[args.length];
        for (int i = 0; i < args.length; i++) {
            wrapped[i] = args[i] instanceof String ? new ChatComponentText((String) args[i]) : args[i];
        }
        player.addChatComponentMessage(new ChatComponentTranslation(key, wrapped));
    }
}

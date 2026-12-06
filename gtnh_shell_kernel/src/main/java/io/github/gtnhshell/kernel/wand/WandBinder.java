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
import io.github.gtnhshell.kernel.console.BindingNamer;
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
    }

    /** 右键：目标已在表里就解绑，不在就绑定。 */
    private static void toggle(ItemStack stack, EntityPlayer player, World world, int x, int y, int z) {
        NBTTagCompound paired = pairedConsole(stack);
        if (paired == null) {
            say(player, "gtnh_shell_kernel.msg.noConsole");
            return;
        }
        TileConsole console = ConsoleRegistry.find(paired.getString(KEY_CONSOLE_ID));
        if (console == null) {
            say(player, "gtnh_shell_kernel.msg.consoleMissing");
            return;
        }
        int dim = world.provider.dimensionId;
        Binding existing = console.bindings()
            .at(dim, x, y, z);
        if (existing != null) {
            console.removeBinding(dim, x, y, z);
            say(player, "gtnh_shell_kernel.msg.unbound", existing.name());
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
        String name = console.allocateName(BindingNamer.base(tile));
        if (!console.addBinding(new Binding(name, dim, x, y, z))) {
            say(player, "gtnh_shell_kernel.msg.full");
            return;
        }
        say(player, "gtnh_shell_kernel.msg.bound", name);
    }

    /**
     * 找到杖指向的那个控制台。
     *
     * <p>
     * 以世界里坐标处的实例为准，而不是直接相信令牌索引：索引可能还留着一个已经卸载的旧实例，
     * 改在旧实例上的数据永远进不了存档。拿到实例后再用令牌核对一次，防止方块换成了别的东西。
     *
     * @param world     当前世界
     * @param paired    杖上存的配对信息
     * @param consoleId 令牌
     * @return 控制台；不在当前世界或令牌对不上时为 null
     */
    private static TileConsole findConsole(World world, NBTTagCompound paired, String consoleId) {
        if (world.provider.dimensionId != paired.getInteger(KEY_DIM)) {
            return null;
        }
        TileEntity tile = world
            .getTileEntity(paired.getInteger(KEY_X), paired.getInteger(KEY_Y), paired.getInteger(KEY_Z));
        if (!(tile instanceof TileConsole)) {
            return null;
        }
        TileConsole console = (TileConsole) tile;
        return consoleId.equals(console.consoleId()) ? console : null;
    }

    /** 服务端改了手持物品的 NBT，要显式推一次，否则客户端看到的还是旧的那份。 */
    private static void syncInventory(EntityPlayer player) {
        if (player instanceof EntityPlayerMP) {
            ((EntityPlayerMP) player).inventoryContainer.detectAndSendChanges();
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

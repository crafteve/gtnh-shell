package io.github.gtnhshell.kernel.wand;

import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentText;
import net.minecraft.world.World;

import gregtech.api.interfaces.metatileentity.IMetaTileEntity;
import io.github.gtnhshell.kernel.console.Binding;
import io.github.gtnhshell.kernel.console.BindingNamer;
import io.github.gtnhshell.kernel.console.TileConsole;
import io.github.gtnhshell.kernel.probe.BlockFacts;

/**
 * 绑定杖：把自己和某个控制台配对，再把机器或容器挂到那个控制台上。
 *
 * <p>
 * 只有两条语义，不设中间态：蹲下右键管控制台（配对/解除配对），右键管目标（绑定/解绑）。
 * 目标与配对信息都存在杖自己的 NBT 里。
 */
public class ItemBindingWand extends Item {

    /** 注册名。 */
    public static final String NAME = "gtnhshell_binding_wand";

    private static final String TAG_CONSOLE = "console";

    /** 构造。 */
    public ItemBindingWand() {
        setUnlocalizedName(NAME);
        setTextureName("gtnh_shell_kernel:gtnhshell_binding_wand");
        setMaxStackSize(1);
        setCreativeTab(CreativeTabs.tabTools);
    }

    @Override
    public boolean onItemUse(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
        float hitX, float hitY, float hitZ) {
        if (world.isRemote) {
            return true;
        }
        TileEntity tile = world.getTileEntity(x, y, z);
        if (player.isSneaking()) {
            return handleConsole(stack, player, world, x, y, z, tile);
        }
        return handleTarget(stack, player, world, x, y, z, tile);
    }

    /** 蹲下右键：配对或解除配对控制台。 */
    private boolean handleConsole(ItemStack stack, EntityPlayer player, World world, int x, int y, int z,
        TileEntity tile) {
        if (!(tile instanceof TileConsole)) {
            say(player, "这里不是控制台。蹲下右键控制台可以配对。");
            return true;
        }
        NBTTagCompound console = consoleTag(stack);
        boolean same = console != null && console.getInteger("dim") == world.provider.dimensionId
            && console.getInteger("x") == x
            && console.getInteger("y") == y
            && console.getInteger("z") == z;
        if (same) {
            stack.getTagCompound()
                .removeTag(TAG_CONSOLE);
            say(player, "已解除与控制台的配对。");
            return true;
        }
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("dim", world.provider.dimensionId);
        tag.setInteger("x", x);
        tag.setInteger("y", y);
        tag.setInteger("z", z);
        if (stack.getTagCompound() == null) {
            stack.setTagCompound(new NBTTagCompound());
        }
        stack.getTagCompound()
            .setTag(TAG_CONSOLE, tag);
        say(player, "已与该控制台配对。");
        return true;
    }

    /** 右键：绑定或解绑目标。 */
    private boolean handleTarget(ItemStack stack, EntityPlayer player, World world, int x, int y, int z,
        TileEntity tile) {
        NBTTagCompound console = consoleTag(stack);
        if (console == null) {
            say(player, "先蹲下右键一个控制台完成配对。");
            return true;
        }
        TileConsole target = consoleAt(world, console);
        if (target == null) {
            say(player, "配对的控制台不在了。");
            return true;
        }
        if (tile == null) {
            say(player, "这里没有方块实体，绑不了。");
            return true;
        }
        String existing = target.nameAt(world.provider.dimensionId, x, y, z);
        if (existing != null) {
            target.remove(existing);
            say(player, "已解除绑定：" + existing);
            return true;
        }
        if (BlockFacts.isHatch(tile)) {
            say(player, "这是 GT 舱室，跟着它的控制器走，不能单独绑定。");
            return true;
        }
        if (!BlockFacts.hasStorage(tile)) {
            say(player, "这个方块没有存储能力，绑了没用。");
            return true;
        }
        IMetaTileEntity machine = BlockFacts.metaOf(tile);
        String name = BindingNamer.next(tile, machine, usedNames(target));
        target.put(new Binding(name, world.provider.dimensionId, x, y, z));
        say(player, "已绑定：" + name);
        return true;
    }

    /** 取配对的控制台方块实体。 */
    private TileConsole consoleAt(World world, NBTTagCompound console) {
        int dim = console.getInteger("dim");
        if (world.provider.dimensionId != dim) {
            return null;
        }
        TileEntity tile = world
            .getTileEntity(console.getInteger("x"), console.getInteger("y"), console.getInteger("z"));
        return tile instanceof TileConsole ? (TileConsole) tile : null;
    }

    /** 已占用名字表。 */
    private java.util.Map<String, Binding> usedNames(TileConsole console) {
        java.util.Map<String, Binding> used = new java.util.HashMap<>();
        for (Binding binding : console.bindings()) {
            used.put(binding.name(), binding);
        }
        return used;
    }

    /** 取杖上的控制台坐标。 */
    private NBTTagCompound consoleTag(ItemStack stack) {
        if (stack.getTagCompound() == null || !stack.getTagCompound()
            .hasKey(TAG_CONSOLE)) {
            return null;
        }
        return stack.getTagCompound()
            .getCompoundTag(TAG_CONSOLE);
    }

    /** 给玩家一句话。 */
    private void say(EntityPlayer player, String message) {
        player.addChatComponentMessage(new ChatComponentText(message));
    }
}

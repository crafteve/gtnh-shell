package io.github.gtnhshell.kernel.wand;

import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ChatComponentText;
import net.minecraft.world.World;

/**
 * 绑定杖：把机器与容器挂到控制台上的工具。
 *
 * <p>
 * 这一版只完成物品本体与贴图，右键只给一句提示；绑定语义在后续接上。
 * 用 {@code onItemUseFirst} 而不是 {@code onItemUse}：右键方块时原版先问方块要不要开界面，
 * 我们的控制台与 GT 机器都会吃掉点击，晚一步就永远收不到。
 */
public class ItemBindingWand extends Item {

    /** 注册名。 */
    public static final String NAME = "gtnhshell_binding_wand";

    /** 构造。 */
    public ItemBindingWand() {
        setUnlocalizedName(NAME);
        setTextureName("gtnh_shell_kernel:binding_wand");
        setMaxStackSize(1);
        setCreativeTab(CreativeTabs.tabTools);
    }

    @Override
    public boolean onItemUseFirst(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
        float hitX, float hitY, float hitZ) {
        if (!world.isRemote) {
            player.addChatComponentMessage(new ChatComponentText("绑定杖：模型与贴图已就位，绑定功能还没接。"));
        }
        return false;
    }
}

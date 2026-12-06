package io.github.gtnhshell.kernel.wand;

import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.gtnhshell.kernel.console.TileConsole;

/**
 * 绑定杖：把机器与容器挂到控制台上的工具。
 *
 * <p>
 * 用 {@code onItemUseFirst} 而不是 {@code onItemUse}：右键方块时原版先问方块要不要开界面，
 * 控制台与 GT 机器都会吃掉点击，晚一步就永远收不到。这里一律返回 true 截断——
 * 客户端在那一刻不可能知道服务端会判通过还是拒绝，所以不做任何分支判断。
 *
 * <p>
 * 潜行右键控制台等于覆盖配对，右键别的方块等于绑定或解绑。所有判断与回执都在服务端完成，
 * 客户端只负责物品栏里的提示文本。
 */
public class ItemBindingWand extends Item {

    /** 注册名。 */
    public static final String NAME = "gtnhshell_binding_wand";

    private static final String KEY_TOOLTIP_CONSOLE = "gtnh_shell_kernel.tooltip.console";

    private static final String KEY_TOOLTIP_COUNT = "gtnh_shell_kernel.tooltip.count";

    private static final String KEY_TOOLTIP_HINT = "gtnh_shell_kernel.tooltip.hint";

    private static final String KEY_TOOLTIP_UNPAIRED = "gtnh_shell_kernel.tooltip.unpaired";

    private static final String KEY_TOOLTIP_UNAVAILABLE = "gtnh_shell_kernel.tooltip.unavailable";

    private static final String KEY_TOOLTIP_PAIR_HINT = "gtnh_shell_kernel.tooltip.pairHint";

    private static final String KEY_TOOLTIP_COUNT_UNIT = "gtnh_shell_kernel.tooltip.countUnit";

    /** 行首方点。 */
    private static final String BULLET = EnumChatFormatting.DARK_GRAY + "\u25aa ";

    /** 标签与值之间的箭头。 */
    private static final String ARROW = EnumChatFormatting.DARK_GRAY + " \u25b8 ";

    /** 无值占位。 */
    private static final String DASH = EnumChatFormatting.DARK_GRAY + "\u2014";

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
        if (world.isRemote) {
            // 客户端返回 true 会让原版跳过 C08 发包，服务端就永远收不到这次右键，所以这里必须放行。
            return false;
        }
        WandBinder.act(stack, player, world, x, y, z);
        return true;
    }

    @Override
    @SideOnly(Side.CLIENT)
    @SuppressWarnings("unchecked")
    public void addInformation(ItemStack stack, EntityPlayer player, List lines, boolean advanced) {
        NBTTagCompound paired = WandBinder.pairedConsole(stack);
        if (paired == null) {
            lines.add(
                BULLET + label(KEY_TOOLTIP_CONSOLE) + ARROW + EnumChatFormatting.RED + translate(KEY_TOOLTIP_UNPAIRED));
            lines.add(
                BULLET + label(KEY_TOOLTIP_HINT) + ARROW + EnumChatFormatting.GRAY + translate(KEY_TOOLTIP_PAIR_HINT));
            return;
        }
        World world = Minecraft.getMinecraft().theWorld;
        TileEntity tile = world == null ? null
            : world.getTileEntity(
                paired.getInteger(WandBinder.KEY_X),
                paired.getInteger(WandBinder.KEY_Y),
                paired.getInteger(WandBinder.KEY_Z));
        if (!(tile instanceof TileConsole)) {
            lines.add(
                BULLET + label(KEY_TOOLTIP_CONSOLE)
                    + ARROW
                    + EnumChatFormatting.RED
                    + translate(KEY_TOOLTIP_UNAVAILABLE));
            lines.add(BULLET + label(KEY_TOOLTIP_COUNT) + ARROW + DASH);
            return;
        }
        TileConsole console = (TileConsole) tile;
        lines.add(
            BULLET + label(KEY_TOOLTIP_CONSOLE)
                + ARROW
                + EnumChatFormatting.AQUA
                + TileConsole.shortToken(console.consoleId())
                + EnumChatFormatting.DARK_GRAY
                + " @ "
                + EnumChatFormatting.YELLOW
                + paired.getInteger(WandBinder.KEY_DIM)
                + EnumChatFormatting.DARK_GRAY
                + " ("
                + EnumChatFormatting.YELLOW
                + paired.getInteger(WandBinder.KEY_X)
                + EnumChatFormatting.DARK_GRAY
                + ","
                + EnumChatFormatting.YELLOW
                + paired.getInteger(WandBinder.KEY_Y)
                + EnumChatFormatting.DARK_GRAY
                + ","
                + EnumChatFormatting.YELLOW
                + paired.getInteger(WandBinder.KEY_Z)
                + EnumChatFormatting.DARK_GRAY
                + ")");
        lines.add(
            BULLET + label(KEY_TOOLTIP_COUNT)
                + ARROW
                + EnumChatFormatting.GREEN
                + StatCollector.translateToLocalFormatted(
                    KEY_TOOLTIP_COUNT_UNIT,
                    console.bindings()
                        .size()));
    }

    /** 取一个固定三汉字宽的标签，保证多行左边界对齐。 */
    private static String label(String key) {
        String text = translate(key);
        StringBuilder padded = new StringBuilder(text);
        while (padded.length() < 3) {
            padded.append('\u3000');
        }
        return EnumChatFormatting.GRAY + padded.toString();
    }

    /** 取翻译后的文本。 */
    private static String translate(String key) {
        return StatCollector.translateToLocal(key);
    }
}

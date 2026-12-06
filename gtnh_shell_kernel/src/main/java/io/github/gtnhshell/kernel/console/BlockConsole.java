package io.github.gtnhshell.kernel.console;

import net.minecraft.block.Block;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.material.Material;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentText;
import net.minecraft.world.World;

/**
 * 控制台方块：工厂里唯一的管理节点，持有绑定表。
 *
 * <p>
 * 不接 AE 也能工作；接上 AE 之后才解锁网络相关能力（后续阶段接）。
 */
public class BlockConsole extends Block implements ITileEntityProvider {

    /** 注册名。 */
    public static final String NAME = "gtnhshell_console";

    /** 构造。 */
    public BlockConsole() {
        super(Material.iron);
        setBlockName(NAME);
        setBlockTextureName("gtnh_shell_kernel:gtnhshell_console");
        setHardness(3.0F);
        setResistance(10.0F);
        setCreativeTab(CreativeTabs.tabMisc);
    }

    @Override
    public TileEntity createNewTileEntity(World world, int meta) {
        return new TileConsole();
    }

    @Override
    public boolean hasTileEntity(int meta) {
        return true;
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX,
        float hitY, float hitZ) {
        if (world.isRemote) {
            return true;
        }
        TileEntity tile = world.getTileEntity(x, y, z);
        if (tile instanceof TileConsole) {
            TileConsole console = (TileConsole) tile;
            player.addChatComponentMessage(
                new ChatComponentText(
                    "控制台：已绑定 " + console.bindings()
                        .size() + " 个目标。"));
            console.syncToClients();
        }
        return true;
    }
}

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
 * 控制台方块：工厂里唯一的管理节点。
 *
 * <p>
 * 世界里不画立方体（渲染类型 -1），外观全部由客户端侧的模型渲染器负责；
 * 物品形态同样走模型，所以不再需要单独的平面图标。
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

    /** 不画立方体，交给方块实体渲染器。 */
    @Override
    public int getRenderType() {
        return -1;
    }

    @Override
    public boolean isOpaqueCube() {
        return false;
    }

    @Override
    public boolean renderAsNormalBlock() {
        return false;
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX,
        float hitY, float hitZ) {
        if (!world.isRemote) {
            player.addChatComponentMessage(new ChatComponentText("控制台：模型已就位，绑定功能还没接。"));
        }
        return true;
    }
}

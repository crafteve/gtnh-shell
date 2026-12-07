package io.github.gtnhshell.kernel.console;

import net.minecraft.block.Block;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.material.Material;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import io.github.gtnhshell.kernel.KernelMod;
import io.github.gtnhshell.kernel.wand.ItemBindingWand;

/**
 * 控制台方块：工厂里唯一的管理节点。
 *
 * <p>
 * 世界里不画立方体（渲染类型 -1），外观全部由客户端侧的模型渲染器负责；物品形态同样走模型。
 *
 * <p>
 * 右键分两种：拿绑定杖时由杖的 {@code onItemUseFirst} 先吃掉，根本走不到这里；
 * 空手右键则把令牌复制到剪贴板，动作本身在客户端专有类里完成，服务端这边什么都不做。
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
    public void onNeighborBlockChange(World world, int x, int y, int z, Block block) {
        TileEntity tile = world.getTileEntity(x, y, z);
        if (tile instanceof TileConsole) {
            ((TileConsole) tile).updateGridState();
        }
    }

    @Override
    public boolean onBlockActivated(World world, int x, int y, int z, EntityPlayer player, int side, float hitX,
        float hitY, float hitZ) {
        if (player.getHeldItem() != null && player.getHeldItem()
            .getItem() instanceof ItemBindingWand) {
            // 杖已经在 onItemUseFirst 里处理，客户端这一侧要把点击让回去，否则会顺手复制令牌。
            return false;
        }
        if (world.isRemote) {
            KernelMod.proxy.onConsoleRightClick(world, x, y, z);
        }
        return true;
    }
}

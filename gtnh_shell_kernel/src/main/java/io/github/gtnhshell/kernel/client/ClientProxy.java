package io.github.gtnhshell.kernel.client;

import net.minecraft.item.Item;
import net.minecraft.world.World;
import net.minecraftforge.client.MinecraftForgeClient;
import net.minecraftforge.common.MinecraftForge;

import cpw.mods.fml.client.registry.ClientRegistry;
import cpw.mods.fml.common.FMLCommonHandler;
import io.github.gtnhshell.kernel.KernelMod;
import io.github.gtnhshell.kernel.console.TileConsole;

/**
 * 客户端代理：注册控制台的方块实体渲染器、物品形态渲染器，以及绑定杖的世界高亮。
 */
public class ClientProxy extends CommonProxy {

    @Override
    public void preInit() {
        ClientRegistry.bindTileEntitySpecialRenderer(TileConsole.class, new ConsoleRenderer());
        MinecraftForgeClient.registerItemRenderer(Item.getItemFromBlock(KernelMod.console), new ConsoleItemRenderer());
        MinecraftForge.EVENT_BUS.register(new WandHighlightRenderer());
        FMLCommonHandler.instance()
            .bus()
            .register(new WandStateRequester());
    }

    @Override
    public void onConsoleRightClick(World world, int x, int y, int z) {
        ConsoleTokenCopier.copy(world, x, y, z);
    }
}

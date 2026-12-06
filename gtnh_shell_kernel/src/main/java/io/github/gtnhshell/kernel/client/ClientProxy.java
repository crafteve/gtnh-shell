package io.github.gtnhshell.kernel.client;

import net.minecraft.item.Item;
import net.minecraftforge.client.MinecraftForgeClient;

import cpw.mods.fml.client.registry.ClientRegistry;
import io.github.gtnhshell.kernel.KernelMod;
import io.github.gtnhshell.kernel.console.TileConsole;

/**
 * 客户端代理：注册控制台的方块实体渲染器与物品形态渲染器。
 */
public class ClientProxy extends CommonProxy {

    @Override
    public void preInit() {
        ClientRegistry.bindTileEntitySpecialRenderer(TileConsole.class, new ConsoleRenderer());
        MinecraftForgeClient.registerItemRenderer(Item.getItemFromBlock(KernelMod.console), new ConsoleItemRenderer());
    }
}

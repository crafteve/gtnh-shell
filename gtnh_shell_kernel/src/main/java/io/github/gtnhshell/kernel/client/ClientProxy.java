package io.github.gtnhshell.kernel.client;

import net.minecraftforge.common.MinecraftForge;

/**
 * 客户端代理：挂上手持高亮渲染。
 */
public class ClientProxy extends CommonProxy {

    @Override
    public void preInit() {
        super.preInit();
        MinecraftForge.EVENT_BUS.register(new WandHighlightRenderer());
    }
}

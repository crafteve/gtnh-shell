package io.github.gtnhshell.kernel.client;

import net.minecraft.world.World;

/**
 * 服务端代理：服务端不需要注册任何渲染物，右键控制台也不产生任何服务端动作。
 */
public class CommonProxy {

    /** 初始化；服务端为空。 */
    public void preInit() {}

    /**
     * 空手右键控制台时的客户端动作；服务端为空实现。
     *
     * @param world 世界
     * @param x     方块坐标
     * @param y     方块坐标
     * @param z     方块坐标
     */
    public void onConsoleRightClick(World world, int x, int y, int z) {}
}

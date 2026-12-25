package io.github.gtnhshell.kernel.world;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.World;

/**
 * 按维度 id 查找服务端已经加载的世界。
 *
 * <p>
 * 跨维度操作的目标可能不在控制台所在世界，统一从这里取目标世界。只遍历服务端现成的已加载世界，
 * 不调用会初始化维度或提供区块的接口，因此查不到时不会顺手加载任何东西。
 *
 * <p>
 * 只允许服务端主线程调用；客户端没有服务端世界列表，需要的数据由同步包带过去。
 */
public final class WorldFinder {

    private WorldFinder() {}

    /**
     * 取指定维度已经加载的世界。
     *
     * @param dimensionId 维度 id
     * @return 已加载的世界；不是服务端环境、该维度没有加载或没有这个世界时为 null
     */
    public static World find(int dimensionId) {
        MinecraftServer server = MinecraftServer.getServer();
        if (server == null || server.worldServers == null) {
            return null;
        }
        for (int index = 0; index < server.worldServers.length; index++) {
            World world = server.worldServers[index];
            if (world != null && world.provider != null && world.provider.dimensionId == dimensionId) {
                return world;
            }
        }
        return null;
    }
}

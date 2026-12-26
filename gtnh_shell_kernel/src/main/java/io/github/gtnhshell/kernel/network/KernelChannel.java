package io.github.gtnhshell.kernel.network;

import net.minecraft.entity.player.EntityPlayerMP;

import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;

/**
 * 内核唯一的网络通道：负责注册与定向发送，不含任何业务判断。
 *
 * <p>
 * 一个通道名只能有一个主人，这里就是那个主人。桥不注册通道，只能通过门面借用这一条。
 * 通道名长度受原版限制（最多二十字符），改名前先确认。
 */
public final class KernelChannel {

    /** 通道名，与模组 id 相同。 */
    public static final String NAME = "gtnh_shell_kernel";

    /** 协议版本；包结构或消息类型变化时加一，两端不一致由收包方拒绝。 */
    public static final int VERSION = 4;

    /** 请求包的判别号。 */
    public static final int ID_REQUEST = 0;

    /** 受理包的判别号。 */
    public static final int ID_ACCEPT = 1;

    /** 结果包的判别号。 */
    public static final int ID_RESULT = 2;

    /** 绑定杖快照查询包（客户端发往服务端）的判别号。 */
    public static final int ID_WAND_QUERY = 3;

    /** 绑定杖快照包（服务端发往客户端）的判别号。 */
    public static final int ID_WAND_STATE = 4;

    /** 实际通道；注册之前为 null。 */
    private static SimpleNetworkWrapper channel;

    private KernelChannel() {}

    /** 创建通道；只在初始化时调用一次。 */
    public static void create() {
        channel = NetworkRegistry.INSTANCE.newSimpleChannel(NAME);
    }

    /**
     * 通道实例，供装配根注册消息。
     *
     * @return 通道；尚未创建时为 null
     */
    public static SimpleNetworkWrapper channel() {
        return channel;
    }

    /**
     * 客户端向服务端发一个包。
     *
     * @param message 包，可为空通道时静默丢弃
     */
    public static void sendToServer(IMessage message) {
        if (channel != null) {
            channel.sendToServer(message);
        }
    }

    /**
     * 服务端向指定玩家发一个包。
     *
     * @param player  目标玩家，为 null 时丢弃
     * @param message 包
     */
    public static void sendToPlayer(EntityPlayerMP player, IMessage message) {
        if (channel != null && player != null) {
            channel.sendTo(message, player);
        }
    }
}

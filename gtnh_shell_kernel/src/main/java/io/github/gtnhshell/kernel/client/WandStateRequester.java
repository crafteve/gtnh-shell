package io.github.gtnhshell.kernel.client;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.network.FMLNetworkEvent;
import io.github.gtnhshell.kernel.network.KernelChannel;
import io.github.gtnhshell.kernel.network.WandQueryMessage;
import io.github.gtnhshell.kernel.wand.ItemBindingWand;
import io.github.gtnhshell.kernel.wand.WandBinder;
import io.github.gtnhshell.kernel.wand.WandStateCache;

/**
 * 客户端在手持已配对绑定杖时向服务端拉取绑定快照。
 *
 * <p>
 * 每 20 tick 最多请求一次，刚换到一把配对的杖时立刻请求一次；服务端主动推送之外的改动由它补齐。
 * 请求包没有参数，服务端只读自己手里的杖。退出服务器时清空缓存与计时。
 */
public final class WandStateRequester {

    /** 两次定期请求之间相隔的 tick 数。 */
    private static final int REQUEST_INTERVAL_TICKS = 20;

    /** 距离下次允许请求还剩多少 tick。 */
    private int ticksUntilRequest;

    /** 上一次看到的配对身份，换了配对信息就立刻请求。 */
    private String lastIdentity = "";

    /**
     * 每个客户端 tick 检查一次手上是否拿着已配对的绑定杖。
     *
     * @param event 客户端 tick 事件
     */
    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft.theWorld == null) {
            return;
        }
        EntityPlayer player = minecraft.thePlayer;
        ItemStack held = player == null ? null : player.getHeldItem();
        NBTTagCompound paired = held != null && held.getItem() instanceof ItemBindingWand
            ? WandBinder.pairedConsole(held)
            : null;
        if (paired == null) {
            lastIdentity = "";
            ticksUntilRequest = 0;
            return;
        }
        String identity = identityOf(paired);
        if (!identity.equals(lastIdentity)) {
            lastIdentity = identity;
            ticksUntilRequest = 0;
        }
        if (ticksUntilRequest > 0) {
            ticksUntilRequest--;
            if (ticksUntilRequest > 0) {
                return;
            }
        }
        KernelChannel.sendToServer(new WandQueryMessage());
        ticksUntilRequest = REQUEST_INTERVAL_TICKS;
    }

    /**
     * 退出服务器时清空快照缓存与请求计时，避免带到下一局。
     *
     * @param event 客户端断开连接事件
     */
    @SubscribeEvent
    public void onDisconnect(FMLNetworkEvent.ClientDisconnectionFromServerEvent event) {
        WandStateCache.clear();
        ticksUntilRequest = 0;
        lastIdentity = "";
    }

    /** 把配对信息拼成可比较的身份串。 */
    private static String identityOf(NBTTagCompound paired) {
        return paired.getString(WandBinder.KEY_CONSOLE_ID) + '|'
            + paired.getInteger(WandBinder.KEY_DIM)
            + '|'
            + paired.getInteger(WandBinder.KEY_X)
            + '|'
            + paired.getInteger(WandBinder.KEY_Y)
            + '|'
            + paired.getInteger(WandBinder.KEY_Z);
    }
}

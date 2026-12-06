package io.github.gtnhshell.kernel;

import net.minecraft.item.Item;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.SidedProxy;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.event.FMLServerStartingEvent;
import cpw.mods.fml.common.event.FMLServerStoppedEvent;
import cpw.mods.fml.common.registry.GameRegistry;
import io.github.gtnhshell.kernel.bridge.ServerExecutor;
import io.github.gtnhshell.kernel.client.CommonProxy;
import io.github.gtnhshell.kernel.console.BlockConsole;
import io.github.gtnhshell.kernel.wand.ItemBindingWand;

/**
 * 内核入口。
 *
 * <p>
 * 服务端的启动与停止事件只派发给 mod 类自身的方法，普通对象注册不上——所以这两个处理器必须留在这里，
 * 不能挪到执行器里。执行器只负责 tick 监听的注册与反注册。
 */
@Mod(
    modid = KernelMod.MODID,
    name = "GTNH Shell Kernel",
    version = "0.0.1",
    acceptedMinecraftVersions = "[1.7.10]",
    dependencies = "required-after:gregtech;")
public class KernelMod {

    public static final String MODID = "gtnh_shell_kernel";

    public static final Logger LOG = LogManager.getLogger(MODID);

    /** 双端代理：服务端只注册内容，客户端额外注册渲染。 */
    @SidedProxy(
        clientSide = "io.github.gtnhshell.kernel.client.ClientProxy",
        serverSide = "io.github.gtnhshell.kernel.client.CommonProxy")
    public static CommonProxy proxy;

    /** 控制台方块。 */
    public static BlockConsole console;

    /** 绑定杖。 */
    public static Item wand;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        console = new BlockConsole();
        GameRegistry.registerBlock(console, BlockConsole.NAME);
        GameRegistry.registerTileEntity(io.github.gtnhshell.kernel.console.TileConsole.class, "gtnhshell_console");

        wand = new ItemBindingWand();
        GameRegistry.registerItem(wand, ItemBindingWand.NAME);

        proxy.preInit();
        LOG.info("gtnh_shell_kernel 启动。");
    }

    /**
     * 服务端启动：挂上 tick 监听。
     *
     * @param event 启动事件
     */
    @Mod.EventHandler
    public void serverStarting(FMLServerStartingEvent event) {
        ServerExecutor.start();
        LOG.info("桥已就绪。");
    }

    /**
     * 服务端停止：摘掉监听并唤醒所有挂起请求。
     *
     * @param event 停止事件
     */
    @Mod.EventHandler
    public void serverStopped(FMLServerStoppedEvent event) {
        ServerExecutor.stop();
    }
}

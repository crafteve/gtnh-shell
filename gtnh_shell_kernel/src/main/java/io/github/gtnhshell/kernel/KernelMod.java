package io.github.gtnhshell.kernel;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.SidedProxy;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.registry.GameRegistry;
import cpw.mods.fml.relauncher.Side;
import io.github.gtnhshell.kernel.bridge.AcceptHandler;
import io.github.gtnhshell.kernel.bridge.ResultHandler;
import io.github.gtnhshell.kernel.client.CommonProxy;
import io.github.gtnhshell.kernel.console.BlockConsole;
import io.github.gtnhshell.kernel.console.TileConsole;
import io.github.gtnhshell.kernel.execution.QueueRegistry;
import io.github.gtnhshell.kernel.execution.RequestHandler;
import io.github.gtnhshell.kernel.network.AcceptMessage;
import io.github.gtnhshell.kernel.network.KernelChannel;
import io.github.gtnhshell.kernel.network.RequestMessage;
import io.github.gtnhshell.kernel.network.ResultMessage;
import io.github.gtnhshell.kernel.network.WandQueryMessage;
import io.github.gtnhshell.kernel.network.WandStateMessage;
import io.github.gtnhshell.kernel.wand.ItemBindingWand;
import io.github.gtnhshell.kernel.wand.WandQueryHandler;
import io.github.gtnhshell.kernel.wand.WandStateHandler;

/**
 * 内核入口：注册控制台方块与方块实体，并把渲染交给客户端代理。
 *
 * <p>
 * 方块与方块实体两端都注册；渲染器只在客户端注册，所以代理必须成对存在。
 */
@Mod(modid = KernelMod.MODID, name = "GTNH Shell Kernel", version = "0.0.1", acceptedMinecraftVersions = "[1.7.10]")
public class KernelMod {

    public static final String MODID = "gtnh_shell_kernel";

    public static final Logger LOG = LogManager.getLogger(MODID);

    /** 双端代理：服务端只注册内容，客户端额外注册模型渲染。 */
    @SidedProxy(
        clientSide = "io.github.gtnhshell.kernel.client.ClientProxy",
        serverSide = "io.github.gtnhshell.kernel.client.CommonProxy")
    public static CommonProxy proxy;

    /** 控制台方块。 */
    public static BlockConsole console;

    /** 绑定杖。 */
    public static ItemBindingWand wand;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        console = new BlockConsole();
        GameRegistry.registerBlock(console, BlockConsole.NAME);
        GameRegistry.registerTileEntity(TileConsole.class, "gtnhshell_console");

        wand = new ItemBindingWand();
        GameRegistry.registerItem(wand, ItemBindingWand.NAME);

        KernelChannel.create();
        KernelChannel.channel()
            .registerMessage(RequestHandler.class, RequestMessage.class, KernelChannel.ID_REQUEST, Side.SERVER);
        KernelChannel.channel()
            .registerMessage(AcceptHandler.class, AcceptMessage.class, KernelChannel.ID_ACCEPT, Side.CLIENT);
        KernelChannel.channel()
            .registerMessage(ResultHandler.class, ResultMessage.class, KernelChannel.ID_RESULT, Side.CLIENT);
        KernelChannel.channel()
            .registerMessage(WandQueryHandler.class, WandQueryMessage.class, KernelChannel.ID_WAND_QUERY, Side.SERVER);
        KernelChannel.channel()
            .registerMessage(WandStateHandler.class, WandStateMessage.class, KernelChannel.ID_WAND_STATE, Side.CLIENT);
        FMLCommonHandler.instance()
            .bus()
            .register(new QueueRegistry());

        proxy.preInit();
        LOG.info("gtnh_shell_kernel 启动。");
    }
}

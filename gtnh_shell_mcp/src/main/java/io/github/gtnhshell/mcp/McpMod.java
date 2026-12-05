package io.github.gtnhshell.mcp;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLLoadCompleteEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.relauncher.Side;
import io.github.gtnhshell.mcp.game.GameBridge;
import io.github.gtnhshell.mcp.protocol.McpEndpoint;

/** 空骨架：只为跑通构建，NEI/MCP 依赖以后单文件搬。 */
@Mod(modid = McpMod.MODID, name = "GTNH Shell MCP", version = "0.0.1", acceptedMinecraftVersions = "[1.7.10]")
public class McpMod {

    public static final String MODID = "gtnh_shell_mcp";
    /** 日志，桥里打失败日志共用。 */
    public static final Logger LOG = LogManager.getLogger("gtnh_shell_mcp");

    /** 本机配置。 */
    private LocalConfig config;

    /** MCP 端点。 */
    private McpEndpoint endpoint;

    /** 游戏桥。 */
    private final GameBridge bridge = new GameBridge();

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        LOG.info("gtnh_shell_mcp 空骨架启动。");
        if (event.getSide() == Side.CLIENT) {
            io.github.gtnhshell.mcp.dev.TestWorldJoiner.init();
        }
        try {
            config = LocalConfig.load(
                event.getModConfigurationDirectory()
                    .toPath());
        } catch (Exception error) {
            LOG.error("GTNH Shell MCP disabled: cannot load local configuration: {}", error.getMessage());
        }
    }

    /**
     * 加载完成事件：启动只读端点并注册游戏桥。
     *
     * @param event 加载完成事件。
     */
    @Mod.EventHandler
    public void loadComplete(FMLLoadCompleteEvent event) {
        if (event.getSide() != Side.CLIENT || config == null || !config.enabled) {
            return;
        }
        try {
            endpoint = new McpEndpoint(config.port, config.token, ToolCatalog.tools(), bridge::execute);
            endpoint.start();
            FMLCommonHandler.instance()
                .bus()
                .register(bridge);
            Runtime.getRuntime()
                .addShutdownHook(new Thread(() -> {
                    endpoint.stop();
                    bridge.close();
                }, "gtnhshell-mcp-shutdown"));
            LOG.info("GTNH Shell MCP read-only endpoint: {}", endpoint.getEndpointUrl());
        } catch (Exception error) {
            LOG.error("GTNH Shell MCP disabled: cannot start endpoint: {}", error.getMessage());
        }
    }
}

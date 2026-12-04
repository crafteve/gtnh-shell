package io.github.gtnhshell.mcp;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.relauncher.Side;

/** 空骨架：只为跑通构建，NEI/MCP 依赖以后单文件搬。 */
@Mod(modid = McpMod.MODID, name = "GTNH Shell MCP", version = "0.0.1", acceptedMinecraftVersions = "[1.7.10]")
public class McpMod {

    public static final String MODID = "gtnh_shell_mcp";
    private static final Logger LOG = LogManager.getLogger("gtnh_shell_mcp");

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        LOG.info("gtnh_shell_mcp 空骨架启动。");
        if (event.getSide() == Side.CLIENT) {
            io.github.gtnhshell.mcp.dev.TestWorldJoiner.init();
        }
    }
}

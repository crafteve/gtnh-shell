package io.github.gtnhshell.kernel;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;

/** 空骨架：只为跑通构建，后续搬地址树与动作层。 */
@Mod(modid = KernelMod.MODID, name = "GTNH Shell Kernel", version = "0.0.1", acceptedMinecraftVersions = "[1.7.10]")
public class KernelMod {

    public static final String MODID = "gtnh_shell_kernel";
    private static final Logger LOG = LogManager.getLogger("gtnh_shell_kernel");

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        LOG.info("gtnh_shell_kernel 空骨架启动。");
    }
}

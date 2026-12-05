package io.github.gtnhshell.mcp.dev;

import java.io.File;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * 开发期自测入口：按启动参数自动进入指定存档，省掉手动点主菜单。
 *
 * <p>
 * 只在设置系统属性时才注册监听，正式游戏不设置该属性，本类完全不干活，不影响玩家。
 * </p>
 */
@SideOnly(Side.CLIENT)
public final class TestWorldJoiner {

    /** 要自动进入的存档目录名，由 Gradle 的 testWorld 属性写进系统属性。 */
    public static final String PROPERTY = "gtnhshell.testWorld";

    /** 本类日志。 */
    private static final Logger LOG = LogManager.getLogger("gtnh_shell_mcp");

    /** 工具类不实例化。 */
    private TestWorldJoiner() {}

    /**
     * 按属性决定是否挂上监听，属性为空时什么都不做。
     */
    public static void init() {
        String world = System.getProperty(PROPERTY, "")
            .trim();
        if (world.isEmpty()) {
            return;
        }
        LOG.info("自测：启动后自动进入世界。");
        FMLCommonHandler.instance()
            .bus()
            .register(new Listener(world));
    }

    /**
     * 客户端 tick 监听器：等到主菜单出现后进入一次世界。
     *
     * <p>
     * 必须公开：Forge 的事件处理器在另一个包内生成，访问非公开内部类会抛异常。
     * </p>
     */
    public static final class Listener {

        /** 目标存档目录名。 */
        private final String world;

        /** 界面连续稳定多少个 tick 才认为加载结束，5 秒左右。 */
        private static final int STABLE_TICKS = 100;

        /** 只尝试一次，失败也不重试，避免在主线程里反复触发。 */
        private boolean attempted;

        /** 上一 tick 的界面类名，用来判断界面是否还在切换。 */
        private String lastScreen;

        /** 当前界面连续稳定的 tick 数。 */
        private int stableTicks;

        /**
         * 构造监听器。
         *
         * @param world 目标存档目录名。
         */
        public Listener(String world) {
            this.world = world;
        }

        /**
         * 客户端 tick：主菜单就绪且尚无世界时，走与原版进入选中世界同一条路径。
         *
         * @param event tick 事件。
         */
        @SubscribeEvent
        public void onClientTick(TickEvent.ClientTickEvent event) {
            if (event.phase != TickEvent.Phase.END || attempted) {
                return;
            }
            Minecraft minecraft = Minecraft.getMinecraft();
            if (minecraft == null || minecraft.theWorld != null) {
                return;
            }
            // 不用 instanceof GuiMainMenu 判主菜单：GTNH 整合包用 custommainmenu 换掉了主菜单类，
            // 那个判断在真实整合包里永远不成立，会一直停在主菜单。改为「界面连续稳定一段时间」。
            GuiScreen screen = minecraft.currentScreen;
            if (screen == null) {
                lastScreen = null;
                stableTicks = 0;
                return;
            }
            String screenName = screen.getClass()
                .getName();
            if (!screenName.equals(lastScreen)) {
                lastScreen = screenName;
                stableTicks = 0;
                return;
            }
            if (++stableTicks < STABLE_TICKS) {
                return;
            }
            File save = new File(minecraft.mcDataDir, "saves/" + world);
            if (!save.isDirectory()) {
                attempted = true;
                LOG.warn("自测：找不到存档目录，跳过自动进入。");
                return;
            }
            attempted = true;
            LOG.info("自测：正在进入世界。");
            minecraft.launchIntegratedServer(world, world, null);
        }
    }
}

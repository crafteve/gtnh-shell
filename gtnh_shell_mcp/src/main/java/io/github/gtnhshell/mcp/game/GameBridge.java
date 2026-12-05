package io.github.gtnhshell.mcp.game;

import static io.github.gtnhshell.mcp.game.Values.map;

import java.util.Arrays;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeoutException;

import net.minecraft.client.Minecraft;

import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.ModContainer;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import io.github.gtnhshell.mcp.McpMod;
import io.github.gtnhshell.mcp.protocol.ToolExecutionException;

/**
 * 游戏桥：HTTP 线程递单子，客户端 tick 线程干活。
 *
 * <p>
 * NEI 系列工具搬进来之前只支持状态查询。
 * </p>
 */
public final class GameBridge {

    /** 客户端纸条箱。 */
    private final GameTaskQueue clientQueue = new GameTaskQueue(8);

    /** 当前世界会话，无世界时为固定值。 */
    private volatile String worldSession = "no_world";

    /** 客户端 tick 数。 */
    private volatile long clientTicks;

    /** 是否已关闭。 */
    private volatile boolean closed;

    /**
     * 客户端 tick：顺手干两张纸条，最多花 2 毫秒。
     *
     * @param event tick 事件。
     */
    @SubscribeEvent
    public void clientTick(TickEvent.ClientTickEvent event) {
        if (closed || event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft == null) {
            return;
        }
        if (minecraft.theWorld == null && !"no_world".equals(worldSession)) {
            worldSession = "no_world";
            clientQueue.invalidate();
        } else if (minecraft.theWorld != null && worldSession.equals("no_world")) {
            worldSession = UUID.randomUUID()
                .toString();
            clientQueue.invalidate();
        }
        clientTicks++;
        clientQueue.drain(2, 2_000_000L);
    }

    /**
     * 执行工具调用，实际干活都在客户端线程里。
     *
     * @param tool      工具名。
     * @param arguments 入参。
     * @return 结果。
     * @throws Exception 执行失败。
     */
    public Map<String, Object> execute(String tool, Map<String, Object> arguments) throws Exception {
        if (closed) {
            throw new ToolExecutionException("stopped", "The game bridge has stopped.");
        }
        String expectedSession = worldSession;
        try {
            Map<String, Object> result;
            if ("get_context".equals(tool)) {
                result = clientQueue.submitAndWait(this::context, 3500);
            } else {
                throw new ToolExecutionException("unknown_tool", "Unknown tool: " + tool);
            }
            if (!worldSession.equals(expectedSession)) {
                throw new ToolExecutionException("world_changed", "The world changed during the request. Query again.");
            }
            return result;
        } catch (ToolExecutionException e) {
            throw e;
        } catch (TimeoutException e) {
            throw new ToolExecutionException(
                "game_not_ticking",
                "The game did not respond before the deadline. It may be paused or loading.");
        } catch (IllegalArgumentException e) {
            String message = e.getMessage() == null ? "Invalid request or unavailable game state" : e.getMessage();
            throw new ToolExecutionException(
                "game_request_failed",
                message.substring(0, Math.min(message.length(), 1024)));
        } catch (InterruptedException e) {
            Thread.currentThread()
                .interrupt();
            throw new ToolExecutionException("cancelled", "The request was cancelled.");
        } catch (Exception e) {
            McpMod.LOG.warn("GTNH Shell MCP tool {} failed", tool, e);
            throw new ToolExecutionException("game_error", "The game adapter failed. See the local game log.");
        }
    }

    /**
     * 组装状态快照。
     *
     * @return 状态快照。
     */
    private Map<String, Object> context() {
        Minecraft minecraft = Minecraft.getMinecraft();
        Map<String, Object> versions = map();
        for (String id : Arrays.asList("NotEnoughItems", "gregtech", "gtnhlib", "gtnhcore")) {
            ModContainer mod = Loader.instance()
                .getIndexedModList()
                .get(id);
            if (mod != null) {
                versions.put(id, mod.getVersion());
            }
        }
        boolean local = minecraft.isIntegratedServerRunning();
        Map<String, Object> data = map(
            "targetPack",
            "GTNH 2.9.0",
            "installedMods",
            versions,
            "worldLoaded",
            minecraft.theWorld != null,
            "mode",
            minecraft.theWorld == null ? "menu" : local ? "singleplayer" : "multiplayer_client",
            "player",
            minecraft.thePlayer == null ? null : minecraft.thePlayer.getCommandSenderName(),
            "capabilities",
            map("recipes", minecraft.theWorld != null, "writeActions", false),
            "summary",
            "GTNH Shell MCP 0.0.1; read-only state query.");
        data.put("worldSessionId", worldSession);
        return data;
    }

    /**
     * 关闭桥并作废待办。
     */
    public void close() {
        closed = true;
        clientQueue.invalidate();
    }
}

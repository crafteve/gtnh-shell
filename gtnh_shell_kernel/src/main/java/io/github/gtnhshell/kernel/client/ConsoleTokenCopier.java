package io.github.gtnhshell.kernel.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.world.World;

import io.github.gtnhshell.kernel.console.TileConsole;

/**
 * 空手右键控制台时，把令牌复制到系统剪贴板。
 *
 * <p>
 * 单独成类的原因：剪贴板与 GuiScreen 都是客户端专有物，放进 {@code BlockConsole} 会让服务端也去加载它们。
 */
public final class ConsoleTokenCopier {

    private ConsoleTokenCopier() {}

    /**
     * 复制指定坐标处控制台的令牌，并在聊天栏给出回执。
     *
     * @param world 客户端世界
     * @param x     方块坐标
     * @param y     方块坐标
     * @param z     方块坐标
     */
    public static void copy(World world, int x, int y, int z) {
        TileEntity tile = world.getTileEntity(x, y, z);
        if (!(tile instanceof TileConsole)) {
            return;
        }
        String consoleId = ((TileConsole) tile).consoleId();
        GuiScreen.setClipboardString(consoleId);
        if (Minecraft.getMinecraft().thePlayer != null) {
            Minecraft.getMinecraft().thePlayer.addChatComponentMessage(
                new ChatComponentTranslation(
                    "gtnh_shell_kernel.msg.tokenCopied",
                    new ChatComponentText(TileConsole.shortToken(consoleId))));
        }
    }
}

package io.github.gtnhshell.kernel.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraftforge.client.event.RenderWorldLastEvent;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import io.github.gtnhshell.kernel.console.Binding;
import io.github.gtnhshell.kernel.console.TileConsole;
import io.github.gtnhshell.kernel.wand.ItemBindingWand;

/**
 * 手持绑定杖时，把已绑定的方块描成半透明绿框。
 *
 * <p>
 * 数据来自客户端自己的 {@link TileConsole} 副本（由方块实体描述包同步），不额外开网络包。
 * 绘制沿用世界渲染的相机偏移，先平移到相对坐标再画六面。
 */
public final class WandHighlightRenderer {

    /** 绿色，含透明度。 */
    private static final float RED = 0.2F;

    private static final float GREEN = 1.0F;

    private static final float BLUE = 0.45F;

    private static final float ALPHA = 0.35F;

    /**
     * 世界渲染末段：手持杖时画已绑定的方块。
     *
     * @param event 渲染事件
     */
    @SubscribeEvent
    public void onRenderWorldLast(RenderWorldLastEvent event) {
        Minecraft minecraft = Minecraft.getMinecraft();
        EntityPlayer player = minecraft.thePlayer;
        if (player == null || minecraft.theWorld == null) {
            return;
        }
        if (player.getHeldItem() == null || !(player.getHeldItem()
            .getItem() instanceof ItemBindingWand)) {
            return;
        }
        double cameraX = RenderManager.renderPosX;
        double cameraY = RenderManager.renderPosY;
        double cameraZ = RenderManager.renderPosZ;
        int dimension = minecraft.theWorld.provider.dimensionId;
        boolean any = false;
        for (Object candidate : minecraft.theWorld.loadedTileEntityList) {
            if (!(candidate instanceof TileConsole)) {
                continue;
            }
            TileConsole console = (TileConsole) candidate;
            for (Binding binding : console.bindings()) {
                if (binding.dim() != dimension) {
                    continue;
                }
                drawBox(binding.x() - cameraX, binding.y() - cameraY, binding.z() - cameraZ, event.partialTicks);
                any = true;
            }
        }
        if (any) {
            restore();
        }
    }

    /** 画一个方块的六个面。 */
    private static void drawBox(double x, double y, double z, float partialTicks) {
        GL11.glPushMatrix();
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glDepthMask(false);
        Tessellator tessellator = Tessellator.instance;
        tessellator.startDrawingQuads();
        tessellator.setColorRGBA_F(RED, GREEN, BLUE, ALPHA);
        // 稍微外扩一点，避免与方块面重合打架。
        double min = -0.001D;
        double max = 1.001D;
        // 下面
        addVertex(tessellator, x, y, z, min, min, min);
        addVertex(tessellator, x, y, z, max, min, min);
        addVertex(tessellator, x, y, z, max, min, max);
        addVertex(tessellator, x, y, z, min, min, max);
        // 上面
        addVertex(tessellator, x, y, z, min, max, max);
        addVertex(tessellator, x, y, z, max, max, max);
        addVertex(tessellator, x, y, z, max, max, min);
        addVertex(tessellator, x, y, z, min, max, min);
        // 北面
        addVertex(tessellator, x, y, z, min, min, min);
        addVertex(tessellator, x, y, z, min, max, min);
        addVertex(tessellator, x, y, z, max, max, min);
        addVertex(tessellator, x, y, z, max, min, min);
        // 南面
        addVertex(tessellator, x, y, z, max, min, max);
        addVertex(tessellator, x, y, z, max, max, max);
        addVertex(tessellator, x, y, z, min, max, max);
        addVertex(tessellator, x, y, z, min, min, max);
        // 西面
        addVertex(tessellator, x, y, z, min, min, max);
        addVertex(tessellator, x, y, z, min, max, max);
        addVertex(tessellator, x, y, z, min, max, min);
        addVertex(tessellator, x, y, z, min, min, min);
        // 东面
        addVertex(tessellator, x, y, z, max, min, min);
        addVertex(tessellator, x, y, z, max, max, min);
        addVertex(tessellator, x, y, z, max, max, max);
        addVertex(tessellator, x, y, z, max, min, max);
        tessellator.draw();
        GL11.glPopMatrix();
    }

    /** 写一个顶点。 */
    private static void addVertex(Tessellator tessellator, double baseX, double baseY, double baseZ, double dx,
        double dy, double dz) {
        tessellator.addVertex(baseX + dx, baseY + dy, baseZ + dz);
    }

    /** 恢复被改动的渲染状态。 */
    private static void restore() {
        GL11.glDepthMask(true);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glEnable(GL11.GL_LIGHTING);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        RenderHelper.disableStandardItemLighting();
    }
}

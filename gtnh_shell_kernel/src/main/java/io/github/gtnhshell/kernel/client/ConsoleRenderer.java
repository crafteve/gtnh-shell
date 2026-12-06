package io.github.gtnhshell.kernel.client;

import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.tileentity.TileEntity;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.opengl.GL11;

/**
 * 控制台在世界里的渲染：方块本身不画立方体，全部交给模型顶点表。
 *
 * <p>
 * 模型坐标以方块中心为水平原点、底面为 y=0，所以平移到方块位置即可。
 * 渲染前整组备份 GL 状态：关光照与剔除（自己给每个面定了明暗，不需要 GL 光照）、
 * 强制白色、启用纹理，画完一次性还原。
 */
public class ConsoleRenderer extends TileEntitySpecialRenderer {

    private static final Logger LOG = LogManager.getLogger("gtnh_shell_kernel");

    /** 是否已经打过一次调用日志。 */
    private static boolean logged;

    @Override
    public void renderTileEntityAt(TileEntity tile, double x, double y, double z, float partialTicks) {
        if (!logged) {
            logged = true;
            LOG.info("[gtnhshell] 方块实体渲染被调用");
        }
        ConsoleModel model = ConsoleModel.get();
        if (model == null) {
            return;
        }
        GL11.glPushMatrix();
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT);
        GL11.glTranslated(x + 0.5D, y, z + 0.5D);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        bindTexture(ConsoleModel.ATLAS);
        model.render();
        GL11.glPopAttrib();
        GL11.glPopMatrix();
    }
}

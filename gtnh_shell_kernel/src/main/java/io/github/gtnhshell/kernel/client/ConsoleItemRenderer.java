package io.github.gtnhshell.kernel.client;

import net.minecraft.client.Minecraft;
import net.minecraft.item.ItemStack;
import net.minecraftforge.client.IItemRenderer;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.opengl.GL11;

/**
 * 控制台在物品栏、手上与掉落物上的渲染。
 *
 * <p>
 * 与世界里共用同一张顶点表，所以背包里看到的就是缩小后的立体塔，不需要额外的平面图标。
 * 模型几何中心不在原点，这里统一往下方挪再缩放，让它在格子里居中。
 */
public class ConsoleItemRenderer implements IItemRenderer {

    private static final Logger LOG = LogManager.getLogger("gtnh_shell_kernel");

    /** 物品形态整体缩放。 */
    private static final float SCALE = 0.95F;

    /** 模型几何中心的 y，用来在格子里居中。 */
    private static final float CENTER_Y = 0.71F;

    /** 是否已经打过一次调用日志。 */
    private static boolean logged;

    @Override
    public boolean handleRenderType(ItemStack item, ItemRenderType type) {
        return type == ItemRenderType.INVENTORY || type == ItemRenderType.EQUIPPED
            || type == ItemRenderType.EQUIPPED_FIRST_PERSON
            || type == ItemRenderType.ENTITY;
    }

    @Override
    public boolean shouldUseRenderHelper(ItemRenderType type, ItemStack item, ItemRendererHelper helper) {
        return helper == ItemRendererHelper.INVENTORY_BLOCK || helper == ItemRendererHelper.ENTITY_BOBBING
            || helper == ItemRendererHelper.ENTITY_ROTATION;
    }

    @Override
    public void renderItem(ItemRenderType type, ItemStack item, Object... data) {
        if (!logged) {
            logged = true;
            LOG.info("[gtnhshell] 物品渲染被调用，type=" + type);
        }
        ConsoleModel model = ConsoleModel.get();
        if (model == null) {
            return;
        }
        GL11.glPushMatrix();
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        Minecraft.getMinecraft()
            .getTextureManager()
            .bindTexture(ConsoleModel.ATLAS);
        switch (type) {
            case INVENTORY:
                GL11.glTranslatef(0.5F, 0.5F, 0.5F);
                GL11.glScalef(SCALE, SCALE, SCALE);
                GL11.glTranslatef(0.0F, -CENTER_Y, 0.0F);
                break;
            case EQUIPPED:
            case EQUIPPED_FIRST_PERSON:
                GL11.glTranslatef(0.5F, 0.45F, 0.5F);
                GL11.glRotatef(-30.0F, 0.0F, 1.0F, 0.0F);
                GL11.glScalef(SCALE, SCALE, SCALE);
                GL11.glTranslatef(0.0F, -CENTER_Y, 0.0F);
                break;
            case ENTITY:
                GL11.glScalef(SCALE, SCALE, SCALE);
                GL11.glTranslatef(0.0F, -CENTER_Y, 0.0F);
                break;
            default:
                break;
        }
        model.render();
        GL11.glPopAttrib();
        GL11.glPopMatrix();
    }
}

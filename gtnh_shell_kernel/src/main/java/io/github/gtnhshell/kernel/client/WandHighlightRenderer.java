package io.github.gtnhshell.kernel.client;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;
import net.minecraftforge.client.event.RenderWorldLastEvent;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import io.github.gtnhshell.kernel.console.Binding;
import io.github.gtnhshell.kernel.wand.ItemBindingWand;
import io.github.gtnhshell.kernel.wand.WandBinder;
import io.github.gtnhshell.kernel.wand.WandState;
import io.github.gtnhshell.kernel.wand.WandStateCache;

/**
 * 手持绑定杖时，把它在当前维度绑定的目标画成六面半透明绿色块。
 *
 * <p>
 * 数据来自服务端同步的配对控制台快照，不要求控制台与玩家在同一维度：快照里取玩家当前维度的绑定，
 * 顶点仍相对控制台坐标烘焙，镜头移动不会触发重建。
 *
 * <p>
 * 每帧只比较快照与当前维度，只有快照变化或换了维度才重建显示列表；控制台不可用时释放列表。
 */
public class WandHighlightRenderer {

    /** 面序号每加一，亮度递减的量，避免整块纯色。 */
    private static final double FACE_SHADE_STEP = 25.0D;

    /** 半透明程度。 */
    private static final float ALPHA = 100 / 255.0F;

    /** 基色：绿。 */
    private static final double BASE_RED = 0x33 / 255.0D;

    private static final double BASE_GREEN = 0xFF / 255.0D;

    private static final double BASE_BLUE = 0x73 / 255.0D;

    /** 六个面的法线方向。 */
    private static final int[][] DIRECTIONS = { { 1, 0, 0 }, { -1, 0, 0 }, { 0, 1, 0 }, { 0, -1, 0 }, { 0, 0, 1 },
        { 0, 0, -1 } };

    /** 每个面对应的四个角，坐标取 0 或 1。 */
    private static final double[][][] CORNERS = { { { 1, 0, 0 }, { 1, 0, 1 }, { 1, 1, 1 }, { 1, 1, 0 } },
        { { 0, 0, 1 }, { 0, 0, 0 }, { 0, 1, 0 }, { 0, 1, 1 } }, { { 0, 1, 1 }, { 1, 1, 1 }, { 1, 1, 0 }, { 0, 1, 0 } },
        { { 0, 0, 0 }, { 1, 0, 0 }, { 1, 0, 1 }, { 0, 0, 1 } }, { { 1, 0, 1 }, { 0, 0, 1 }, { 0, 1, 1 }, { 1, 1, 1 } },
        { { 0, 0, 0 }, { 0, 1, 0 }, { 1, 1, 0 }, { 1, 0, 0 } } };

    /** 烘焙基准点，顶点都相对它存，避免远处坐标的浮点抖动。 */
    private int originX;

    private int originY;

    private int originZ;

    private int listId = -1;

    private World cachedWorld;

    private WandState cachedState;

    private int cachedDim = Integer.MIN_VALUE;

    /**
     * 每个世界渲染帧调一次。
     *
     * @param event 世界渲染事件
     */
    @SubscribeEvent
    public void onRenderWorldLast(RenderWorldLastEvent event) {
        Minecraft minecraft = Minecraft.getMinecraft();
        World world = minecraft.theWorld;
        if (world != cachedWorld) {
            release();
            cachedWorld = world;
        }
        EntityPlayer player = minecraft.thePlayer;
        if (world == null || player == null) {
            return;
        }
        ItemStack held = player.getHeldItem();
        if (held == null || !(held.getItem() instanceof ItemBindingWand)) {
            return;
        }
        NBTTagCompound paired = WandBinder.pairedConsole(held);
        if (paired == null) {
            return;
        }
        WandState state = WandStateCache.find(
            paired.getString(WandBinder.KEY_CONSOLE_ID),
            paired.getInteger(WandBinder.KEY_DIM),
            paired.getInteger(WandBinder.KEY_X),
            paired.getInteger(WandBinder.KEY_Y),
            paired.getInteger(WandBinder.KEY_Z));
        if (state == null || !state.available()) {
            if (listId != -1) {
                release();
            }
            return;
        }
        int dim = world.provider.dimensionId;
        if (listId == -1 || !state.equals(cachedState) || dim != cachedDim) {
            rebuild(state, dim);
        }
        draw();
    }

    /** 重建显示列表：只放玩家当前维度里的绑定目标，顶点相对控制台坐标烘焙。 */
    private void rebuild(WandState state, int dim) {
        release();
        cachedState = state;
        cachedDim = dim;
        originX = state.x();
        originY = state.y();
        originZ = state.z();

        List<Binding> visible = state.bindingsIn(dim);
        Set<Long> positions = new HashSet<>();
        for (Binding binding : visible) {
            positions.add(pack(binding.x(), binding.y(), binding.z()));
        }

        listId = GL11.glGenLists(1);
        GL11.glNewList(listId, GL11.GL_COMPILE);
        Tessellator tessellator = Tessellator.instance;
        tessellator.startDrawingQuads();
        for (Binding binding : visible) {
            drawBox(tessellator, positions, binding.x(), binding.y(), binding.z());
        }
        tessellator.draw();
        GL11.glEndList();
    }

    /** 画一个方块，与集合里相邻的面跳过——那些面反正在内部看不见。 */
    private void drawBox(Tessellator tessellator, Set<Long> positions, int x, int y, int z) {
        for (int face = 0; face < DIRECTIONS.length; face++) {
            int[] direction = DIRECTIONS[face];
            if (positions.contains(pack(x + direction[0], y + direction[1], z + direction[2]))) {
                continue;
            }
            double shade = 1.0D - face / FACE_SHADE_STEP;
            float red = (float) (BASE_RED * shade);
            float green = (float) (BASE_GREEN * shade);
            float blue = (float) (BASE_BLUE * shade);
            double[][] corners = CORNERS[face];
            for (int i = 0; i < corners.length; i++) {
                tessellator.setColorRGBA_F(red, green, blue, ALPHA);
                tessellator
                    .addVertex(x - originX + corners[i][0], y - originY + corners[i][1], z - originZ + corners[i][2]);
            }
        }
    }

    /** 画一遍已烘焙的列表。 */
    private void draw() {
        if (listId == -1) {
            return;
        }
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT);
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glDisable(GL11.GL_ALPHA_TEST);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glDepthMask(false);
        GL11.glPushMatrix();
        GL11.glTranslated(
            originX - RenderManager.renderPosX,
            originY - RenderManager.renderPosY,
            originZ - RenderManager.renderPosZ);
        GL11.glCallList(listId);
        GL11.glPopMatrix();
        GL11.glPopAttrib();
    }

    /** 释放显示列表并让缓存失效。 */
    private void release() {
        if (listId != -1) {
            GL11.glDeleteLists(listId, 1);
            listId = -1;
        }
        cachedState = null;
        cachedDim = Integer.MIN_VALUE;
    }

    /** 把方块坐标压成一个长整数，只用于同维度内的邻接判断。 */
    private static long pack(int x, int y, int z) {
        return ((long) (x & 0x3FFFFFF) << 38) | ((long) (z & 0x3FFFFFF) << 12) | (y & 0xFFF);
    }
}

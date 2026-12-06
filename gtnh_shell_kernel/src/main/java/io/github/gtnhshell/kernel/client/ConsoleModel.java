package io.github.gtnhshell.kernel.client;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.resources.IResource;
import net.minecraft.util.ResourceLocation;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * 控制台的模型：把 Blockbench 导出的 JSON 盒子表摊平成顶点表，交给 Tessellator 绘制。
 *
 * <p>
 * 不用 Forge 的 obj 加载器：它返回的对象非 null，但画出来是空的，无法确认组是否解析成功。
 * 这里自己读 JSON，每个盒子六个面、UV 已在生成资源时烘焙成图集坐标，解析一次缓存下来。
 *
 * <p>
 * 顶点的坐标以方块中心为水平原点、底面为 y=0，与世界里 TESR 的平移约定一致；
 * 物品栏那边自己缩放平移。
 */
public final class ConsoleModel {

    private static final Logger LOG = LogManager.getLogger("gtnh_shell_kernel");

    /** 模型源文件。 */
    private static final ResourceLocation SOURCE = new ResourceLocation("gtnh_shell_kernel:models/console.json");

    /** 图集贴图。 */
    public static final ResourceLocation ATLAS = new ResourceLocation(
        "gtnh_shell_kernel:textures/models/console_atlas.png");

    /** 六个面的固定顺序，与下方两张表一一对应。 */
    private static final String[] DIRECTIONS = { "north", "south", "east", "west", "up", "down" };

    /** 每个面的四个角，按外法线逆时针：三个分量依次表示该角取 x2/y2/z2（1）还是 x1/y1/z1（0）。 */
    private static final int[][][] CORNERS = { { { 1, 0, 0 }, { 0, 0, 0 }, { 0, 1, 0 }, { 1, 1, 0 } },
        { { 0, 0, 1 }, { 1, 0, 1 }, { 1, 1, 1 }, { 0, 1, 1 } }, { { 1, 0, 1 }, { 1, 0, 0 }, { 1, 1, 0 }, { 1, 1, 1 } },
        { { 0, 0, 0 }, { 0, 0, 1 }, { 0, 1, 1 }, { 0, 1, 0 } }, { { 0, 1, 1 }, { 1, 1, 1 }, { 1, 1, 0 }, { 0, 1, 0 } },
        { { 0, 0, 0 }, { 1, 0, 0 }, { 1, 0, 1 }, { 0, 0, 1 } } };

    /** 每个面对应的 UV 角序：0=左上 1=右上 2=右下 3=左下。 */
    private static final int[][] UV_ORDER = { { 2, 3, 0, 1 }, { 3, 2, 1, 0 }, { 3, 2, 1, 0 }, { 3, 2, 1, 0 },
        { 3, 2, 1, 0 }, { 0, 1, 2, 3 } };

    /** 每个面的固定明暗，让平面贴图有立体感；没有法线，只能靠颜色分面。 */
    private static final float[] SHADE = { 0.8F, 0.8F, 0.6F, 0.6F, 1.0F, 0.5F };

    /** 每个面在顶点表里占的长度：12 个坐标 + 8 个 UV + 1 个明暗。 */
    private static final int STRIDE = 21;

    /** 摊平后的顶点表。 */
    private final float[] geometry;

    /** 面数。 */
    private final int faces;

    /** 缓存实例。 */
    private static ConsoleModel instance;

    /** 是否尝试过加载。 */
    private static boolean attempted;

    private ConsoleModel(float[] geometry, int faces) {
        this.geometry = geometry;
        this.faces = faces;
    }

    /**
     * 取模型。
     *
     * @return 模型；读取或解析失败为 null
     */
    public static ConsoleModel get() {
        if (!attempted) {
            attempted = true;
            try {
                instance = load();
            } catch (Throwable t) {
                LOG.error("[gtnhshell] 控制台模型解析失败", t);
                instance = null;
            }
            LOG.info("[gtnhshell] 控制台模型解析结果：" + (instance == null ? "失败" : "成功，面数 " + instance.faces));
        }
        return instance;
    }

    /**
     * 画全部面。调用方负责绑定贴图与设置 GL 状态。
     */
    public void render() {
        Tessellator tessellator = Tessellator.instance;
        tessellator.startDrawingQuads();
        for (int face = 0; face < faces; face++) {
            int offset = face * STRIDE;
            float shade = geometry[offset + 20];
            tessellator.setColorOpaque_F(shade, shade, shade);
            for (int corner = 0; corner < 4; corner++) {
                int point = offset + corner * 3;
                int uv = offset + 12 + corner * 2;
                tessellator.addVertexWithUV(
                    geometry[point],
                    geometry[point + 1],
                    geometry[point + 2],
                    geometry[uv],
                    geometry[uv + 1]);
            }
        }
        tessellator.draw();
    }

    /** 读文件并摊平。 */
    private static ConsoleModel load() throws Exception {
        IResource resource = Minecraft.getMinecraft()
            .getResourceManager()
            .getResource(SOURCE);
        JsonObject root;
        try (InputStreamReader reader = new InputStreamReader(resource.getInputStream(), StandardCharsets.UTF_8)) {
            root = new JsonParser().parse(reader)
                .getAsJsonObject();
        }
        float atlas = root.get("atlas_size")
            .getAsFloat();
        JsonArray elements = root.getAsJsonArray("elements");
        List<float[]> built = new ArrayList<>();
        for (JsonElement element : elements) {
            JsonObject box = element.getAsJsonObject();
            JsonArray from = box.getAsJsonArray("from");
            JsonArray to = box.getAsJsonArray("to");
            double x1 = from.get(0)
                .getAsDouble();
            double y1 = from.get(1)
                .getAsDouble();
            double z1 = from.get(2)
                .getAsDouble();
            double x2 = to.get(0)
                .getAsDouble();
            double y2 = to.get(1)
                .getAsDouble();
            double z2 = to.get(2)
                .getAsDouble();
            JsonObject rotation = box.has("rotation") ? box.getAsJsonObject("rotation") : null;
            double angle = rotation == null ? 0.0D
                : Math.toRadians(
                    rotation.get("angle")
                        .getAsDouble());
            String axis = rotation == null ? "y"
                : rotation.get("axis")
                    .getAsString();
            double ox = 0.0D;
            double oy = 0.0D;
            double oz = 0.0D;
            if (rotation != null) {
                JsonArray origin = rotation.getAsJsonArray("origin");
                ox = origin.get(0)
                    .getAsDouble();
                oy = origin.get(1)
                    .getAsDouble();
                oz = origin.get(2)
                    .getAsDouble();
            }
            JsonObject facesOfBox = box.getAsJsonObject("faces");
            for (int direction = 0; direction < DIRECTIONS.length; direction++) {
                JsonObject face = facesOfBox.getAsJsonObject(DIRECTIONS[direction]);
                if (face == null) {
                    continue;
                }
                JsonArray uv = face.getAsJsonArray("uv");
                float u1 = uv.get(0)
                    .getAsFloat();
                float v1 = uv.get(1)
                    .getAsFloat();
                float u2 = uv.get(2)
                    .getAsFloat();
                float v2 = uv.get(3)
                    .getAsFloat();
                float[][] uvSet = { { u1, v1 }, { u2, v1 }, { u2, v2 }, { u1, v2 } };
                float[] out = new float[STRIDE];
                for (int corner = 0; corner < 4; corner++) {
                    int[] pick = CORNERS[direction][corner];
                    double px = pick[0] == 1 ? x2 : x1;
                    double py = pick[1] == 1 ? y2 : y1;
                    double pz = pick[2] == 1 ? z2 : z1;
                    if (rotation != null && Math.abs(angle) > 1.0E-9D) {
                        double rx = px - ox;
                        double ry = py - oy;
                        double rz = pz - oz;
                        double cos = Math.cos(angle);
                        double sin = Math.sin(angle);
                        if ("y".equals(axis)) {
                            double nx = rx * cos - rz * sin;
                            double nz = rx * sin + rz * cos;
                            px = nx + ox;
                            pz = nz + oz;
                        } else if ("x".equals(axis)) {
                            double ny = ry * cos - rz * sin;
                            double nz = ry * sin + rz * cos;
                            py = ny + oy;
                            pz = nz + oz;
                        } else {
                            double nx = rx * cos - ry * sin;
                            double ny = rx * sin + ry * cos;
                            px = nx + ox;
                            py = ny + oy;
                        }
                    }
                    out[corner * 3] = (float) ((px - 8.0D) / 16.0D);
                    out[corner * 3 + 1] = (float) (py / 16.0D);
                    out[corner * 3 + 2] = (float) ((pz - 8.0D) / 16.0D);
                    float[] uvPick = uvSet[UV_ORDER[direction][corner]];
                    out[12 + corner * 2] = uvPick[0] / atlas;
                    out[12 + corner * 2 + 1] = uvPick[1] / atlas;
                }
                out[20] = SHADE[direction];
                built.add(out);
            }
        }
        float[] geometry = new float[built.size() * STRIDE];
        for (int index = 0; index < built.size(); index++) {
            System.arraycopy(built.get(index), 0, geometry, index * STRIDE, STRIDE);
        }
        return new ConsoleModel(geometry, built.size());
    }
}

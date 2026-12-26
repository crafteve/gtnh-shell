package io.github.gtnhshell.kernel.identity;

import java.util.List;

import net.minecraft.tileentity.TileEntity;

import gregtech.api.metatileentity.MetaTileEntity;

/** 探测和投料共用 GT 染料编号，不能按羊毛方块的反向编号解释。 */
public final class HatchColors {

    private static final String UNCOLORED = "uncolored";
    private static final List<String> DYES = List.of(
        "black",
        "red",
        "green",
        "brown",
        "blue",
        "purple",
        "cyan",
        "light_gray",
        "gray",
        "pink",
        "lime",
        "yellow",
        "light_blue",
        "magenta",
        "orange",
        "white");

    private HatchColors() {}

    /** 失效仓的旧颜色不可信；GT 对缺失底座也返回 -1，必须先检查底座。 */
    public static Integer read(MetaTileEntity hatch) {
        try {
            if (hatch.getBaseMetaTileEntity() instanceof TileEntity tile && !tile.isInvalid()
                && tile.getWorldObj() != null) {
                return (int) hatch.getColor();
            }
        } catch (RuntimeException e) {
            return null;
        }
        return null;
    }

    /** 将机器读数转成契约名，无法识别的颜色不能当成未染色。 */
    public static String name(Integer colorId) {
        if (colorId == null) {
            return "unknown";
        }
        if (colorId == -1) {
            return UNCOLORED;
        }
        return colorId >= 0 && colorId < DYES.size() ? DYES.get(colorId) : "unknown";
    }

    /** 判断目标颜色是否为可选的规范名称。 */
    public static boolean valid(String color) {
        return color != null && (UNCOLORED.equals(color) || DYES.contains(color));
    }

    /** 仅具体仓槽允许省略染色条件；显式颜色永远不能被仓号覆盖。 */
    public static boolean matches(String hatchColor, boolean explicit, String toColor) {
        return toColor == null ? explicit || UNCOLORED.equals(hatchColor) : toColor.equals(hatchColor);
    }
}

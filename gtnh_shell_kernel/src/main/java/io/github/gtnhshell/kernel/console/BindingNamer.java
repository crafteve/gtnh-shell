package io.github.gtnhshell.kernel.console;

import java.util.Locale;
import java.util.Map;

import net.minecraft.tileentity.TileEntity;

import gregtech.api.interfaces.metatileentity.IMetaTileEntity;
import gregtech.api.metatileentity.implementations.MTEBasicMachine;
import gregtech.api.metatileentity.implementations.MTEMultiBlockBase;

/**
 * 绑定名生成：按旧仓库口径从机器自己的名字推导基名，再拼电压等级。
 *
 * <p>
 * 第一版不允许玩家改名，所以名字完全由推导决定；重名时插入序号。
 */
public final class BindingNamer {

    private static final String[] TIERS = { "ULV", "LV", "MV", "HV", "EV", "IV", "LuV", "ZPM", "UV", "UHV", "UEV",
        "UIV", "UMV", "UXV" };

    private BindingNamer() {}

    /**
     * 生成一个在现有绑定里不重复的名字。
     *
     * @param tile    目标方块实体
     * @param machine 目标方块实体对应的元实体，可为 null
     * @param used    已占用的名字
     * @return 名字
     */
    public static String next(TileEntity tile, IMetaTileEntity machine, Map<String, Binding> used) {
        String base = sanitize(baseNameOf(tile));
        String tier = tierOf(machine);
        String candidate = base + "-" + tier;
        if (!used.containsKey(candidate)) {
            return candidate;
        }
        int serial = 2;
        while (used.containsKey(base + "-" + serial + "-" + tier)) {
            serial++;
        }
        return base + "-" + serial + "-" + tier;
    }

    /** 从方块实体自己的名字推导基名。 */
    private static String baseNameOf(TileEntity tile) {
        String key = null;
        if (tile instanceof net.minecraft.inventory.IInventory) {
            key = ((net.minecraft.inventory.IInventory) tile).getInventoryName();
        }
        if (key == null || key.isEmpty()) {
            return "container";
        }
        String cleaned = key.replaceAll("(^gt\\.blockmachines\\.)|(\\.name$)|(\\.tier\\.\\d+)", "");
        String[] parts = cleaned.split("\\.");
        return parts.length > 0 ? parts[parts.length - 1] : "container";
    }

    /** 电压名：多方块取能源仓等级，单方块取机器等级，其余 none。 */
    private static String tierOf(IMetaTileEntity machine) {
        if (machine instanceof MTEMultiBlockBase) {
            MTEMultiBlockBase multi = (MTEMultiBlockBase) machine;
            if (multi.mEnergyHatches.isEmpty()) {
                return "none";
            }
            return tierName((int) multi.getInputVoltageTier());
        }
        if (machine instanceof MTEBasicMachine) {
            return tierName(((MTEBasicMachine) machine).mTier);
        }
        return "none";
    }

    /** 等级数字转名字，越界给 none。 */
    private static String tierName(int tier) {
        return tier >= 0 && tier < TIERS.length ? TIERS[tier] : "none";
    }

    /** 限制在地址安全字符集内。 */
    private static String sanitize(String raw) {
        String value = raw.toLowerCase(Locale.ROOT)
            .replaceAll("[^a-z0-9_-]", "-")
            .replaceAll("-{2,}", "-");
        return value.isEmpty() ? "container" : value;
    }
}

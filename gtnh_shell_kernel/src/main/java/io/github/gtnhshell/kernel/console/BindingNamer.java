package io.github.gtnhshell.kernel.console;

import java.util.Locale;

import net.minecraft.inventory.IInventory;
import net.minecraft.tileentity.TileEntity;

import gregtech.api.interfaces.metatileentity.IMetaTileEntity;
import gregtech.api.metatileentity.implementations.MTEBasicMachine;
import gregtech.api.metatileentity.implementations.MTEMultiBlockBase;
import io.github.gtnhshell.kernel.probe.BlockFacts;

/**
 * 绑定名生成：从目标方块自己的名字推导基名，再拼电压等级。
 *
 * <p>
 * 第一版不允许玩家改名，所以名字完全由推导决定；重名与序号由 {@link BindingTable#allocate(String)} 负责。
 */
public final class BindingNamer {

    private static final String[] TIERS = { "ULV", "LV", "MV", "HV", "EV", "IV", "LuV", "ZPM", "UV", "UHV", "UEV",
        "UIV", "UMV", "UXV" };

    private BindingNamer() {}

    /**
     * 推导一个绑定基名，形如 {@code macerator-lv}。
     *
     * @param tile 目标方块实体
     * @return 基名，只含小写字母、数字、下划线与短横
     */
    public static String base(TileEntity tile) {
        IMetaTileEntity machine = BlockFacts.metaOf(tile);
        return sanitize(rawName(tile, machine)) + "-" + tierOf(machine);
    }

    /** 从方块实体自己的名字取末段。 */
    private static String rawName(TileEntity tile, IMetaTileEntity machine) {
        if (tile instanceof IInventory) {
            String key = ((IInventory) tile).getInventoryName();
            if (key != null && !key.isEmpty()) {
                String[] parts = key.split("\\.");
                return parts[parts.length - 1];
            }
        }
        if (machine != null) {
            return machine.getClass()
                .getSimpleName();
        }
        return "container";
    }

    /** 电压名：多方块取能源仓等级，单方块取机器等级，其余 none。 */
    private static String tierOf(IMetaTileEntity machine) {
        if (machine instanceof MTEBasicMachine) {
            return tierName(((MTEBasicMachine) machine).mTier);
        }
        if (machine instanceof MTEMultiBlockBase) {
            MTEMultiBlockBase multi = (MTEMultiBlockBase) machine;
            if (multi.mEnergyHatches != null && !multi.mEnergyHatches.isEmpty()) {
                return tierName((int) multi.getInputVoltageTier());
            }
        }
        return "none";
    }

    /** 等级数字转名字，越界给 none。 */
    private static String tierName(int tier) {
        return tier >= 0 && tier < TIERS.length ? TIERS[tier] : "none";
    }

    /** 限制在地址安全字符集内。 */
    private static String sanitize(String raw) {
        String value = raw == null ? ""
            : raw.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9_-]", "-")
                .replaceAll("-{2,}", "-");
        while (value.startsWith("-")) {
            value = value.substring(1);
        }
        while (value.endsWith("-")) {
            value = value.substring(0, value.length() - 1);
        }
        return value.isEmpty() ? "container" : value;
    }
}

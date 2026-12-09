package io.github.gtnhshell.kernel.probe;

import java.util.ArrayList;
import java.util.List;

import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.implementations.MTEMultiBlockBase;
import gregtech.common.tileentities.machines.IDualInputHatch;

/**
 * 多方块仓的唯一名单：探针与搬运都按这个顺序走。
 *
 * <p>
 * 顺序就是 9 组仓：输入总线、双输入仓（样板输入总线）、输出总线、输入仓、输出仓、能量、发电机、维修、消音。
 * 以后加新仓型只改这里。过不过滤特殊仓由调用方决定：探针不过滤，搬运跳过 ME 与压缩仓。
 */
public final class HatchOrder {

    private HatchOrder() {}

    /**
     * 一组仓与它的输入输出角色。
     *
     * @param hatches 同组仓列表，可能为 null
     * @param input   是否当输入用
     * @param output  是否当输出用
     */
    public record Group(List<? extends MetaTileEntity> hatches, boolean input, boolean output) {}

    /**
     * 按固定顺序给出 9 组仓。
     *
     * @param multi 控制器
     * @return 9 组仓，顺序固定
     */
    public static List<Group> groups(MTEMultiBlockBase multi) {
        return List.of(
            new Group(multi.mInputBusses, true, false),
            new Group(dualInputHatches(multi), true, false),
            new Group(multi.mOutputBusses, false, true),
            new Group(multi.mInputHatches, true, false),
            new Group(multi.mOutputHatches, false, true),
            new Group(multi.mEnergyHatches, false, false),
            new Group(multi.mDynamoHatches, false, false),
            new Group(multi.mMaintenanceHatches, false, false),
            new Group(multi.mMufflerHatches, false, false));
    }

    /**
     * 带样板的双输入仓（样板输入总线等）：它们不登记在 {@code mInputBusses} 里，单独一份名单。
     *
     * <p>
     * 与输入总线按对象身份去重：万一某个实现两边都登记，探针只该看到一次。
     *
     * @param multi 控制器
     * @return 可作为输入仓读的元实体
     */
    private static List<MetaTileEntity> dualInputHatches(MTEMultiBlockBase multi) {
        if (multi.mDualInputHatches == null || multi.mDualInputHatches.isEmpty()) {
            return List.of();
        }
        List<MetaTileEntity> hatches = new ArrayList<>();
        for (IDualInputHatch hatch : multi.mDualInputHatches) {
            if (hatch instanceof MetaTileEntity mte && !containsSame(multi.mInputBusses, mte)) {
                hatches.add(mte);
            }
        }
        return hatches;
    }

    /** 名单里有没有同一个对象。 */
    private static boolean containsSame(List<? extends MetaTileEntity> haystack, MetaTileEntity needle) {
        for (MetaTileEntity item : haystack) {
            if (item == needle) {
                return true;
            }
        }
        return false;
    }
}

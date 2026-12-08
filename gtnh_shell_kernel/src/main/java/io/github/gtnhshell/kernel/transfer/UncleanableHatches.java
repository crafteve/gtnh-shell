package io.github.gtnhshell.kernel.transfer;

import gregtech.api.metatileentity.MetaTileEntity;
import gtPlusPlus.xmod.gregtech.api.metatileentity.implementations.MTEHatchFluidGenerator;

/**
 * 会自动补充内容的仓：清空它没有意义，越清越多。
 *
 * <p>
 * 目前只有 GT++ 的流体生成类（蓄水仓、空气进气仓及其子类）。按父类判断而不是按具体类，
 * 这样同族新增子类时不需要再改名单。
 */
public final class UncleanableHatches {

    /** 跳过原因的固定码。 */
    public static final String SKIP_FLUID_GENERATOR = "fluid_generator";

    private UncleanableHatches() {}

    /**
     * 是否为自动补充类仓。
     *
     * @param hatch 仓
     * @return 会自动补充时为 true
     */
    public static boolean isUncleanable(MetaTileEntity hatch) {
        return hatch instanceof MTEHatchFluidGenerator;
    }
}

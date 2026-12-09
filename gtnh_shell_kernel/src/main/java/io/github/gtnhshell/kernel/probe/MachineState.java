package io.github.gtnhshell.kernel.probe;

import gregtech.api.interfaces.metatileentity.IMetaTileEntity;

/**
 * 机器是否正在加工：清场与配电路共用这一份判定。
 *
 * <p>
 * 只看进度与配方检查结果，不碰世界；具体怎么读字段归 {@link MachineReading} 管，
 * 这里只把它的读数翻译成一个是非。
 * 判不出来（不是 GT 机器）时按「没在跑」处理，由调用方的类型校验先拦住。
 */
public final class MachineState {

    private MachineState() {}

    /**
     * 机器是否在加工。
     *
     * @param meta 机器元实体
     * @return 在跑为 true
     */
    public static boolean isRunning(IMetaTileEntity meta) {
        return MachineReading.read(meta)
            .running();
    }
}

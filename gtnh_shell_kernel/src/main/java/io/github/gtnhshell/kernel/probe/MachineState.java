package io.github.gtnhshell.kernel.probe;

import gregtech.api.interfaces.metatileentity.IMetaTileEntity;
import gregtech.api.metatileentity.implementations.MTEBasicMachine;
import gregtech.api.metatileentity.implementations.MTEMultiBlockBase;

/**
 * 机器是否正在加工：清场与配电路共用这一份判定。
 *
 * <p>
 * 只看进度与配方检查结果，不碰世界；单方块读字段，多方块用反射读同名字段。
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
        int now;
        int total;
        if (meta instanceof MTEBasicMachine single) {
            now = single.mProgresstime;
            total = single.mMaxProgresstime;
        } else if (meta instanceof MTEMultiBlockBase multi) {
            Integer nowValue = Reflect.intField(multi, "mProgresstime");
            Integer totalValue = Reflect.intField(multi, "mMaxProgresstime");
            now = nowValue == null ? 0 : nowValue;
            total = totalValue == null ? 0 : totalValue;
        } else {
            return false;
        }
        return MachinePhase.RUNNING.equals(MachinePhase.of(SingleMachineReader.checkOf(meta), now, total));
    }
}

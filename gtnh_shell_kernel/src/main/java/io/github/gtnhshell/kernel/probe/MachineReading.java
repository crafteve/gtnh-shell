package io.github.gtnhshell.kernel.probe;

import gregtech.api.interfaces.metatileentity.IMetaTileEntity;
import gregtech.api.metatileentity.implementations.MTEBasicMachine;
import gregtech.api.metatileentity.implementations.MTEMultiBlockBase;

/**
 * 一台机器一次的运行状态读数：阶段、进度、配方检查结果。
 *
 * <p>
 * 单方块直接读字段，多方块用反射读同名字段，判定口径统一走 {@link MachinePhase}。
 * 「机器在不在跑」与「值守收产物要等多久」都读这一份，不允许出现第三种读法。
 *
 * <p>
 * 不读世界、不读配方：{@code mLastRecipe} 已弃用，进度与检查结果足够判断机器处境。
 * 不是 GT 机器时返回 {@link MachinePhase#IDLE}，由调用方的类型校验先拦住。
 *
 * @param phase         阶段：running、blocked 或 idle
 * @param progressNow   当前进度
 * @param progressTotal 总进度
 * @param check         配方检查结果 id；读不到时为 null
 */
public record MachineReading(String phase, int progressNow, int progressTotal, String check) {

    private static final MachineReading ABSENT = new MachineReading(MachinePhase.IDLE, 0, 0, null);

    /**
     * 读一台机器。
     *
     * @param meta 机器元实体，可为 null
     * @return 读数；不是 GT 机器时为「闲着、零进度、无检查结果」
     */
    public static MachineReading read(IMetaTileEntity meta) {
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
            return ABSENT;
        }
        String check = SingleMachineReader.checkOf(meta);
        return new MachineReading(MachinePhase.of(check, now, total), now, total, check);
    }

    /**
     * 是否正在加工。
     *
     * @return 阶段为 running 时为 true
     */
    public boolean running() {
        return MachinePhase.RUNNING.equals(phase);
    }
}

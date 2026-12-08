package io.github.gtnhshell.kernel.transfer;

import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import gregtech.api.interfaces.metatileentity.IMetaTileEntity;
import gregtech.api.interfaces.tileentity.IGregTechTileEntity;
import gregtech.api.metatileentity.implementations.MTEBasicMachine;
import gregtech.api.metatileentity.implementations.MTEMultiBlockBase;
import io.github.gtnhshell.kernel.console.Binding;
import io.github.gtnhshell.kernel.console.TileConsole;
import io.github.gtnhshell.kernel.probe.Reflect;

/**
 * 绑定 id 解析出来的 GT 机器：绑定、区块、方块实体、元实体与成形状态。
 *
 * <p>
 * 搬运、清场、配电路都要先做这一串检查，只在这里写一遍；失败时带回具体原因，
 * 调用方原样透传，不再各自拼错误码。
 *
 * @param id          绑定 id
 * @param tile        方块实体；失败时为 null
 * @param meta        元实体；失败时为 null
 * @param multiblock  是否多方块控制器
 * @param failureCode 失败原因；成功时为 null
 */
public record MachineTarget(String id, TileEntity tile, IMetaTileEntity meta, boolean multiblock, String failureCode) {

    /**
     * 按绑定 id 解析目标。
     *
     * @param console 控制台
     * @param id      绑定 id
     * @return 解析结果；失败时 {@link #failureCode()} 非空
     */
    public static MachineTarget resolve(TileConsole console, String id) {
        if (console == null) {
            return failed(id, "console_not_loaded");
        }
        World world = console.getWorldObj();
        if (world == null) {
            return failed(id, "console_not_loaded");
        }
        Binding binding = console.bindings()
            .byId(id);
        if (binding == null) {
            return failed(id, "bad_target");
        }
        if (binding.dim() != world.provider.dimensionId) {
            return failed(id, "dimension_mismatch");
        }
        if (!world.blockExists(binding.x(), binding.y(), binding.z())) {
            return failed(id, "unloaded");
        }
        TileEntity tile = world.getTileEntity(binding.x(), binding.y(), binding.z());
        if (tile == null) {
            return failed(id, "unloaded");
        }
        IMetaTileEntity meta = metaOf(tile);
        if (!isMachine(meta)) {
            return failed(id, "not_a_machine");
        }
        if (meta instanceof MTEMultiBlockBase multi && !Boolean.TRUE.equals(Reflect.boolField(multi, "mMachine"))) {
            return failed(id, "not_formed");
        }
        return new MachineTarget(id, tile, meta, meta instanceof MTEMultiBlockBase, null);
    }

    /**
     * 是否解析成功。
     *
     * @return 成功为 true
     */
    public boolean ok() {
        return failureCode == null;
    }

    /**
     * 取方块的元实体。
     *
     * @param tile 方块实体
     * @return 元实体；不是 GT 方块时为 null
     */
    public static IMetaTileEntity metaOf(TileEntity tile) {
        return tile instanceof IGregTechTileEntity gregtech ? gregtech.getMetaTileEntity() : null;
    }

    /**
     * 是不是 GT 加工机器。
     *
     * @param meta 元实体
     * @return 是单方块机器或多方块控制器时为 true
     */
    public static boolean isMachine(IMetaTileEntity meta) {
        return meta instanceof MTEBasicMachine || meta instanceof MTEMultiBlockBase;
    }

    /** 造一个失败结果。 */
    private static MachineTarget failed(String id, String code) {
        return new MachineTarget(id, null, null, false, code);
    }
}

package io.github.gtnhshell.kernel.probe;

import net.minecraft.inventory.IInventory;
import net.minecraft.tileentity.TileEntity;

import com.google.gson.JsonArray;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import gregtech.api.interfaces.ICleanroom;
import gregtech.api.interfaces.ICleanroomReceiver;
import gregtech.api.interfaces.IConfigurationCircuitSupport;
import gregtech.api.interfaces.metatileentity.IMetaTileEntity;
import gregtech.api.interfaces.tileentity.IGregTechTileEntity;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.implementations.MTEBasicMachine;
import gregtech.api.metatileentity.implementations.MTEMultiBlockBase;
import gregtech.api.util.FakeCleanroom;
import gregtech.common.tileentities.machines.multi.MTECleanroom;
import io.github.gtnhshell.kernel.identity.HatchIds;

/**
 * 读取机器的虚拟选路电路槽与超净间环境，并追加到探测 JSON。
 *
 * <p>
 * 只读：不写电路、不改洁净度、不加载区块。虚拟电路只列 GT 允许选择的真实槽位；
 * 单方块固定报告自己的电路槽（不可选择时标 unsupported），多方块只列可选仓。
 * 超净间只看机器所处的环境与 GT 的豁免，不按当前配方或空闲状态猜测；非 GT 方块省略两个字段。
 */
public final class MachineEnvironmentReader {

    /** 没有虚拟电路槽字段的默认空数组。 */
    private static final String FIELD_VIRTUAL_CIRCUIT = "virtualCircuit";

    /** 超净间环境字段。 */
    private static final String FIELD_CLEANROOM = "cleanroom";

    private static final String STATUS_EMPTY = "empty";
    private static final String STATUS_CONFIGURED = "configured";
    private static final String STATUS_UNKNOWN = "unknown";
    private static final String STATUS_UNSUPPORTED = "unsupported";

    private static final String REASON_OK_FULL = "超净间有效，洁净度 100%，环境达标，无洁净度损失风险。";
    private static final String REASON_OK_PARTIAL = "超净间有效，环境达标；洁净度低于 100%，产物可能按概率损失。";
    private static final String REASON_MISSING = "未接入超净间，环境不达标。";
    private static final String REASON_INVALID = "超净间结构无效或不完整，环境不达标。";
    private static final String REASON_ZERO = "超净间洁净度为 0%，环境不达标，需恢复洁净度。";
    private static final String REASON_BYPASSED = "服务端已开启超净间豁免（cleanroom_bypass），按 100% 洁净度放行。";
    private static final String REASON_MULTI_UNKNOWN = "多方块控制器的超净间环境无法可靠判断；可能被拦截，也不能排除产物损失。";
    private static final String REASON_NOT_APPLICABLE = "该方块不参与超净间环境判定。";
    private static final String REASON_NO_RECEIVER = "无法读取该机器的超净间引用；可能被拦截，也不能排除产物损失。";
    private static final String REASON_READ_FAILED = "读取超净间状态失败；可能被拦截，也不能排除产物损失。";

    private MachineEnvironmentReader() {}

    /**
     * 向探测 JSON 追加 {@code virtualCircuit} 与 {@code cleanroom}。
     *
     * <p>
     * 供探针投影完成后调用；非 GT 方块不写任何字段。前置条件是调用方已经读取到方块实体，
     * 本方法只读且不抛异常，副作用仅限于覆盖传入 JSON 上这两个字段。
     *
     * @param json 探测结果 JSON，可为 null
     * @param tile 方块实体，可为 null
     */
    public static void append(JsonObject json, TileEntity tile) {
        if (json == null || tile == null) {
            return;
        }
        IMetaTileEntity meta;
        try {
            meta = tile instanceof IGregTechTileEntity gregtech ? gregtech.getMetaTileEntity() : null;
        } catch (RuntimeException error) {
            return;
        }
        if (!(meta instanceof MetaTileEntity)) {
            return;
        }
        json.add(FIELD_VIRTUAL_CIRCUIT, virtualCircuit(tile, meta));
        json.add(FIELD_CLEANROOM, cleanroomOf(meta));
    }

    /**
     * 枚举机器上的虚拟选路电路槽。
     *
     * <p>
     * 多方块只列 {@code allowSelectCircuit()} 返回 true 的真实可选仓，仓键由坐标派生，与探针的
     * hatches 字段一致；单方块始终列出自己的电路槽（不可选择时标 unsupported）。没有槽时给空数组。
     */
    private static JsonArray virtualCircuit(TileEntity tile, IMetaTileEntity meta) {
        JsonArray rows = new JsonArray();
        if (meta instanceof MTEMultiBlockBase multi) {
            for (HatchOrder.Group group : HatchOrder.groups(multi)) {
                if (group.hatches() == null) {
                    continue;
                }
                for (IMetaTileEntity entity : group.hatches()) {
                    if (!(entity instanceof MetaTileEntity hatch)
                        || !(hatch instanceof IConfigurationCircuitSupport support)) {
                        continue;
                    }
                    Boolean selectable = selectable(support);
                    if (Boolean.FALSE.equals(selectable)) {
                        continue;
                    }
                    String hatchId = hatchIdOf(hatch);
                    int slot = slotOf(support);
                    if (selectable == null) {
                        rows.add(circuitEntry(hatchId, slot, false, null, STATUS_UNKNOWN));
                        continue;
                    }
                    rows.add(circuitValueEntry(hatchId, slot, inventoryOfHatch(hatch)));
                }
            }
            return rows;
        }
        if (meta instanceof IConfigurationCircuitSupport support) {
            IInventory inventory = tile instanceof IInventory ? (IInventory) tile : null;
            rows.add(circuitRow(null, support, inventory));
        }
        return rows;
    }

    /**
     * 读一个可配置槽的行数据。
     *
     * <p>
     * 四个状态各自对应：{@code empty} 表示可选且读数为 0（空槽或清空），{@code configured} 表示
     * 可选且读到编号，{@code unknown} 表示允许选择但读数不可得，{@code unsupported} 表示 GT
     * 明确不允许在此选择虚拟电路。
     */
    static JsonObject circuitRow(String hatch, IConfigurationCircuitSupport support, IInventory inventory) {
        Boolean selectable = selectable(support);
        int slot = slotOf(support);
        if (selectable == null) {
            return circuitEntry(hatch, slot, false, null, STATUS_UNKNOWN);
        }
        if (!selectable) {
            return circuitEntry(hatch, slot, false, null, STATUS_UNSUPPORTED);
        }
        return circuitValueEntry(hatch, slot, inventory);
    }

    /** 可选槽的值：空槽读作 0，非电路物品或读不到都记未知。 */
    private static JsonObject circuitValueEntry(String hatch, int slot, IInventory inventory) {
        Integer circuit = inventory == null ? null : CircuitValue.readSlot(inventory, slot);
        if (circuit == null) {
            return circuitEntry(hatch, slot, true, null, STATUS_UNKNOWN);
        }
        if (circuit == 0) {
            return circuitEntry(hatch, slot, true, circuit, STATUS_EMPTY);
        }
        return circuitEntry(hatch, slot, true, circuit, STATUS_CONFIGURED);
    }

    /** 一条虚拟电路行。 */
    static JsonObject circuitEntry(String hatch, int slot, boolean supported, Integer circuit, String status) {
        JsonObject row = new JsonObject();
        row.add("hatch", hatch == null ? JsonNull.INSTANCE : new JsonPrimitive(hatch));
        row.addProperty("slot", slot);
        row.addProperty("supported", supported);
        if (circuit == null) {
            row.add("circuit", JsonNull.INSTANCE);
        } else {
            row.addProperty("circuit", circuit);
        }
        row.addProperty("status", status);
        return row;
    }

    /** GT 是否允许在该槽选择虚拟电路；读取失败返回 null。 */
    private static Boolean selectable(IConfigurationCircuitSupport support) {
        try {
            return support.allowSelectCircuit();
        } catch (RuntimeException error) {
            return null;
        }
    }

    /** 槽位下标；读取失败给 -1，由状态标记读不到。 */
    private static int slotOf(IConfigurationCircuitSupport support) {
        try {
            return support.getCircuitSlot();
        } catch (RuntimeException error) {
            return -1;
        }
    }

    /** 仓的库存，与探针读仓同源：取仓底座方块实体本身。 */
    private static IInventory inventoryOfHatch(MetaTileEntity hatch) {
        try {
            Object base = hatch.getBaseMetaTileEntity();
            return base instanceof IInventory ? (IInventory) base : null;
        } catch (RuntimeException error) {
            return null;
        }
    }

    /** 仓的稳定键，与探针的 hatches 字段同源：由仓坐标派生。 */
    private static String hatchIdOf(MetaTileEntity hatch) {
        try {
            Object base = hatch.getBaseMetaTileEntity();
            if (base instanceof TileEntity tile) {
                return HatchIds.of(tile.xCoord, tile.yCoord, tile.zCoord);
            }
        } catch (RuntimeException error) {
            return STATUS_UNKNOWN;
        }
        return HatchIds.of(0, 0, 0);
    }

    /**
     * 读一台 GT 机器的超净间环境。
     *
     * <p>
     * 单方块读它注册的 {@code ICleanroom} 引用；超净间控制器读自身；其它多方块没有可核实的通用口径，
     * 保守记 unknown；其余 GT 方块不参与超净判定记 not_applicable。
     */
    static JsonObject cleanroomOf(IMetaTileEntity meta) {
        if (meta instanceof MTECleanroom cleanroom) {
            return describeCleanroom(cleanroom);
        }
        if (meta instanceof MTEBasicMachine) {
            Object receiver;
            try {
                receiver = Reflect.field(meta, "cleanroomReference");
            } catch (RuntimeException error) {
                return unknownCleanroom(REASON_NO_RECEIVER);
            }
            if (!(receiver instanceof ICleanroomReceiver cleanroomReceiver)) {
                return unknownCleanroom(REASON_NO_RECEIVER);
            }
            ICleanroom cleanroom;
            try {
                cleanroom = cleanroomReceiver.getCleanroom();
            } catch (RuntimeException error) {
                return unknownCleanroom(REASON_READ_FAILED);
            }
            return describeCleanroom(cleanroom);
        }
        if (meta instanceof MTEMultiBlockBase) {
            return unknownCleanroom(REASON_MULTI_UNKNOWN);
        }
        return notApplicableCleanroom();
    }

    /**
     * 按 GT 的真实判定描述一个超净间引用。
     *
     * <p>
     * 与 {@code MTEBasicMachine.checkRecipe(boolean)} 同口径：引用非空、{@code isValidCleanroom()}
     * 为 true 且洁净度不为 0 才算达标；{@code FakeCleanroom.INSTANCE} 是显式豁免的唯一标识。
     */
    static JsonObject describeCleanroom(ICleanroom cleanroom) {
        if (cleanroom == null) {
            return cleanroomEntry("missing", false, null, REASON_MISSING);
        }
        if (cleanroom == FakeCleanroom.INSTANCE) {
            return cleanroomEntry("bypassed", true, 100.0, REASON_BYPASSED);
        }
        boolean valid;
        try {
            valid = cleanroom.isValidCleanroom();
        } catch (RuntimeException error) {
            return unknownCleanroom(REASON_READ_FAILED);
        }
        Integer cleanness = null;
        try {
            cleanness = cleanroom.getCleanness();
        } catch (RuntimeException ignored) {
            // 读不到洁净度时继续按结构有效性分类；需要百分比的状态会写成 null。
        }
        Double percent = cleanness == null ? null : percentOf(cleanness);
        if (!valid) {
            return cleanroomEntry("invalid", false, percent, REASON_INVALID);
        }
        if (cleanness == null) {
            return unknownCleanroom(REASON_READ_FAILED);
        }
        if (cleanness == 0) {
            return cleanroomEntry("zero", false, percent, REASON_ZERO);
        }
        return cleanroomEntry("ok", true, percent, percent == 100.0 ? REASON_OK_FULL : REASON_OK_PARTIAL);
    }

    /** 未知的超净间环境。 */
    static JsonObject unknownCleanroom(String reason) {
        return cleanroomEntry(STATUS_UNKNOWN, null, null, reason);
    }

    /** 不参与超净间环境判定的方块。 */
    static JsonObject notApplicableCleanroom() {
        return cleanroomEntry("not_applicable", null, null, REASON_NOT_APPLICABLE);
    }

    /** 一条超净间环境读数；不可知或不适用的布尔与百分比写成 null。 */
    static JsonObject cleanroomEntry(String status, Boolean requirementMet, Double cleannessPercent, String reason) {
        JsonObject json = new JsonObject();
        json.addProperty("status", status);
        if (requirementMet == null) {
            json.add("requirementMet", JsonNull.INSTANCE);
        } else {
            json.addProperty("requirementMet", requirementMet);
        }
        if (cleannessPercent == null) {
            json.add("cleannessPercent", JsonNull.INSTANCE);
        } else {
            json.addProperty("cleannessPercent", cleannessPercent);
        }
        json.addProperty("reason", reason);
        return json;
    }

    /** 洁净度 0..10000 转 0..100 的百分比，越界时夹到边界。 */
    private static Double percentOf(int cleanness) {
        double percent = cleanness / 100.0;
        if (percent < 0.0) {
            return 0.0;
        }
        if (percent > 100.0) {
            return 100.0;
        }
        return percent;
    }
}

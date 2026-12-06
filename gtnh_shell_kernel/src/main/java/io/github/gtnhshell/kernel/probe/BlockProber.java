package io.github.gtnhshell.kernel.probe;

import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTankInfo;
import net.minecraftforge.fluids.IFluidHandler;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import gregtech.api.interfaces.metatileentity.IMetaTileEntity;
import gregtech.api.metatileentity.implementations.MTEBasicMachine;
import gregtech.api.metatileentity.implementations.MTEMultiBlockBase;
import gregtech.common.tileentities.machines.MTEHatchInputBusME;
import gregtech.common.tileentities.machines.outputme.MTEHatchOutputBusME;
import io.github.gtnhshell.kernel.bridge.BridgeCodec;

/**
 * 方块槽位探针：只读一个方块，产出六组结构。
 *
 * <p>
 * 取世界只用 {@link DimensionManager#getWorld(int)}：另一个常见入口在维度未初始化时会当场建维度。
 * 区块判定只用 {@link World#blockExists}：{@code getTileEntity} 会经区块提供器主动加载区块。
 *
 * <p>
 * 每组各自兜住异常：第三方方块的读取方法抛运行时异常是常态，不能让一个坏方块打断服务端 tick。
 */
public final class BlockProber {

    private BlockProber() {}

    /**
     * 探读一个方块。
     *
     * @param dim 维度 id
     * @param x   方块坐标
     * @param y   方块坐标
     * @param z   方块坐标
     * @return JSON 文本
     */
    public static String probe(int dim, int x, int y, int z) {
        World world = DimensionManager.getWorld(dim);
        if (world == null) {
            return BridgeCodec.error("dim_not_loaded");
        }
        if (!world.blockExists(x, y, z)) {
            return BridgeCodec.error("chunk_not_loaded");
        }
        JsonObject root = new JsonObject();
        root.addProperty("dim", dim);
        root.addProperty("x", x);
        root.addProperty("y", y);
        root.addProperty("z", z);
        root.addProperty(
            "block",
            "block:" + net.minecraft.block.Block.blockRegistry.getNameForObject(world.getBlock(x, y, z))
                + ":"
                + world.getBlockMetadata(x, y, z));
        TileEntity tile = world.getTileEntity(x, y, z);
        if (tile == null) {
            return BridgeCodec.encode(root);
        }
        root.addProperty(
            "tile",
            tile.getClass()
                .getName());
        root.addProperty("storage", BlockFacts.hasStorage(tile));
        root.addProperty("hatch", BlockFacts.isHatch(tile));
        JsonArray errors = new JsonArray();
        slots(root, tile, errors);
        tanks(root, tile, errors);
        gt(root, tile, errors);
        me(root, tile, errors);
        multi(root, tile, errors);
        if (errors.size() > 0) {
            root.add("errors", errors);
        }
        return BridgeCodec.encode(root);
    }

    /** 第二组：槽位表。 */
    private static void slots(JsonObject root, TileEntity tile, JsonArray errors) {
        try {
            if (!(tile instanceof IInventory)) {
                return;
            }
            IInventory inventory = (IInventory) tile;
            int size = inventory.getSizeInventory();
            GtMachineLayout.Layout layout = GtMachineLayout.of(tile);
            SlotRole[] roles = layout == null ? null
                : MachineSlotLayout.rolesOf(
                    size,
                    layout.inputStart(),
                    layout.inputCount(),
                    layout.outputStart(),
                    layout.outputCount(),
                    layout.circuitSlot(),
                    layout.specialSlot());
            IMetaTileEntity meta = BlockFacts.metaOf(tile);
            JsonArray array = new JsonArray();
            int[] seen = new int[SlotRole.values().length];
            for (int slot = 0; slot < size; slot++) {
                SlotRole role = roles == null ? SlotRole.UNKNOWN : roles[slot];
                seen[role.ordinal()]++;
                JsonObject entry = new JsonObject();
                entry.addProperty("address", role.wire() + "-" + seen[role.ordinal()]);
                entry.addProperty("i", slot);
                entry.addProperty("role", role.wire());
                entry.addProperty("valid", meta == null || meta.isValidSlot(slot));
                ItemStack stack = inventory.getStackInSlot(slot);
                if (stack != null) {
                    entry.addProperty("item", identity(stack));
                    entry.addProperty("n", stack.stackSize);
                }
                entry.addProperty("max", inventory.getInventoryStackLimit());
                array.add(entry);
            }
            if (array.size() > 0) {
                root.add("slots", array);
            }
        } catch (Throwable t) {
            addError(errors, "slots", t);
        }
    }

    /** 第四组：流体罐。 */
    /** 第四组：流体罐。机器与普通容器走不同的数据源。 */
    private static void tanks(JsonObject root, TileEntity tile, JsonArray errors) {
        try {
            IMetaTileEntity meta = BlockFacts.metaOf(tile);
            if (meta instanceof MTEBasicMachine) {
                machineTanks(root, (MTEBasicMachine) meta);
                return;
            }
            if (!(tile instanceof IFluidHandler)) {
                return;
            }
            FluidTankInfo[] info = ((IFluidHandler) tile).getTankInfo(ForgeDirection.UNKNOWN);
            if (info == null) {
                return;
            }
            JsonArray array = new JsonArray();
            for (int index = 0; index < info.length; index++) {
                if (info[index] == null || info[index].capacity <= 0) {
                    continue;
                }
                JsonObject entry = new JsonObject();
                entry.addProperty("i", index);
                entry.addProperty("role", index == 0 ? "input" : "output");
                if (info[index].fluid != null) {
                    entry.addProperty("fluid", fluidIdentity(info[index].fluid));
                    entry.addProperty("amount", info[index].fluid.amount);
                } else {
                    entry.addProperty("amount", 0);
                }
                entry.addProperty("capacity", info[index].capacity);
                array.add(entry);
            }
            if (array.size() > 0) {
                root.add("tanks", array);
            }
        } catch (Throwable t) {
            addError(errors, "tanks", t);
        }
    }

    /**
     * 基础机器的流体罐。
     *
     * <p>
     * 机器有没有进料罐、产物罐由 {@code hasInputFluidSlot} / {@code hasOutputFluidSlot} 两个 protected
     * 布尔字段决定，{@code getTankInfo} 只是按开关返回 0/1/2 格；直接按格数报会出「0 mB 假罐」。
     * 反射失败才退回按格数报。
     */
    private static void machineTanks(JsonObject root, MTEBasicMachine machine) {
        int capacity = machine.getCapacity();
        Boolean hasInput = ProbeReflect.booleanField(machine, "hasInputFluidSlot");
        Boolean hasOutput = ProbeReflect.booleanField(machine, "hasOutputFluidSlot");
        JsonArray array = new JsonArray();
        if (hasInput != null && hasOutput != null) {
            if (!hasInput && !hasOutput) {
                return;
            }
            if (hasInput) {
                addTank(array, 0, "input", machine.getFillableStack(), capacity);
            }
            if (hasOutput) {
                addTank(array, 1, "output", machine.getDrainableStack(), capacity);
            }
            root.add("tanks", array);
            return;
        }
        FluidTankInfo[] info = machine.getTankInfo(ForgeDirection.UNKNOWN);
        if (info == null || info.length == 0) {
            return;
        }
        if (info.length == 1) {
            addTank(array, 0, "input", machine.getFillableStack(), capacity);
        } else {
            addTank(array, 0, "input", machine.getFillableStack(), capacity);
            addTank(array, 1, "output", machine.getDrainableStack(), capacity);
        }
        root.add("tanks", array);
    }

    /** 追加一个罐。 */
    private static void addTank(JsonArray array, int index, String role, FluidStack stack, int capacity) {
        JsonObject entry = new JsonObject();
        entry.addProperty("i", index);
        entry.addProperty("role", role);
        if (stack != null) {
            entry.addProperty("fluid", fluidIdentity(stack));
            entry.addProperty("amount", stack.amount);
        } else {
            entry.addProperty("amount", 0);
        }
        entry.addProperty("capacity", capacity);
        array.add(entry);
    }

    /** 第三组：GT 机器语义。 */
    private static void gt(JsonObject root, TileEntity tile, JsonArray errors) {
        try {
            IMetaTileEntity meta = BlockFacts.metaOf(tile);
            if (meta == null) {
                return;
            }
            JsonObject object = new JsonObject();
            object.addProperty(
                "metaTile",
                meta.getClass()
                    .getName());
            GtMachineLayout.Layout layout = GtMachineLayout.of(tile);
            if (layout == null) {
                root.add("gt", object);
                return;
            }
            object.addProperty("inputStart", layout.inputStart());
            object.addProperty("outputStart", layout.outputStart());
            object.addProperty("circuitSlot", layout.circuitSlot());
            object.addProperty("specialSlot", layout.specialSlot());
            if (layout.recipeMap() != null) {
                object.addProperty("recipeMap", layout.recipeMap());
            }
            object.addProperty("progress", layout.progress());
            object.addProperty("maxProgress", layout.maxProgress());
            root.add("gt", object);
        } catch (Throwable t) {
            addError(errors, "gt", t);
        }
    }

    /** 第五组：ME 总线。 */
    private static void me(JsonObject root, TileEntity tile, JsonArray errors) {
        try {
            IMetaTileEntity meta = BlockFacts.metaOf(tile);
            String kind = null;
            if (meta instanceof MTEHatchInputBusME) {
                kind = "input_bus";
            } else if (meta instanceof MTEHatchOutputBusME) {
                kind = "output_bus";
            }
            if (kind == null) {
                return;
            }
            JsonObject object = new JsonObject();
            object.addProperty("kind", kind);
            root.add("me", object);
        } catch (Throwable t) {
            addError(errors, "me", t);
        }
    }

    /** 第六组：多方块成员坐标。 */
    private static void multi(JsonObject root, TileEntity tile, JsonArray errors) {
        try {
            IMetaTileEntity meta = BlockFacts.metaOf(tile);
            if (!(meta instanceof MTEMultiBlockBase)) {
                return;
            }
            MTEMultiBlockBase controller = (MTEMultiBlockBase) meta;
            JsonObject object = new JsonObject();
            object.add("inputBuses", positions(controller.mInputBusses));
            object.add("outputBuses", positions(controller.mOutputBusses));
            object.add("inputHatches", positions(controller.mInputHatches));
            object.add("outputHatches", positions(controller.mOutputHatches));
            root.add("multi", object);
        } catch (Throwable t) {
            addError(errors, "multi", t);
        }
    }

    /** 把仓列表转成坐标数组。 */
    private static JsonArray positions(Iterable<? extends IMetaTileEntity> members) {
        JsonArray array = new JsonArray();
        if (members == null) {
            return array;
        }
        for (IMetaTileEntity member : members) {
            if (member == null) {
                continue;
            }
            Object base = member.getBaseMetaTileEntity();
            if (!(base instanceof TileEntity)) {
                continue;
            }
            TileEntity at = (TileEntity) base;
            JsonObject entry = new JsonObject();
            entry.addProperty("x", at.xCoord);
            entry.addProperty("y", at.yCoord);
            entry.addProperty("z", at.zCoord);
            array.add(entry);
        }
        return array;
    }

    /** 物品身份：与 mcp 的检索口径一致，恒带 meta。 */
    private static String identity(ItemStack stack) {
        Item item = stack.getItem();
        Object name = Item.itemRegistry.getNameForObject(item);
        return "item:" + name + ":" + stack.getItemDamage();
    }

    /** 流体身份。 */
    private static String fluidIdentity(FluidStack stack) {
        return "fluid:" + stack.getFluid()
            .getName();
    }

    /** 记一条组内错误。 */
    private static void addError(JsonArray errors, String group, Throwable t) {
        JsonObject entry = new JsonObject();
        entry.addProperty("group", group);
        String message = t.getClass()
            .getSimpleName() + ": "
            + t.getMessage();
        entry.addProperty("message", message.length() > 200 ? message.substring(0, 200) : message);
        errors.add(entry);
    }
}

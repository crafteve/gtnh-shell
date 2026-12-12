package io.github.gtnhshell.kernel.probe;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.FluidTankInfo;
import net.minecraftforge.fluids.IFluidHandler;

import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.Content;
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.SlotGroup;

/**
 * 把物品槽与流体罐读成纯数据。
 *
 * <p>
 * 只做一件事：给定一段槽位或一段罐，给出分组与内容。分组带容量，内容只列有东西的。
 * 所有读取都吞掉运行时异常——探针是诊断工具，一个坏方块不该让整份报告失败。
 */
public final class SlotReader {

    private SlotReader() {}

    /**
     * 造一个物品槽分组。
     *
     * @param role  角色名
     * @param start 起始槽号
     * @param count 槽位数量
     * @param limit 每格上限，可为 null
     * @return 分组；数量为零时返回 null
     */
    public static SlotGroup itemGroup(String role, int start, int count, Integer limit) {
        if (count <= 0) {
            return null;
        }
        List<String> ids = new ArrayList<>(count);
        for (int index = 0; index < count; index++) {
            ids.add(String.valueOf(start + index));
        }
        return new SlotGroup(role, ids, limit, null);
    }

    /**
     * 造一个流体槽分组。
     *
     * @param role  角色名
     * @param from  起止罐下标
     * @param to    结束罐下标（不含）
     * @param tanks 罐信息
     * @return 分组；区间为空时返回 null
     */
    public static SlotGroup fluidGroup(String role, int from, int to, List<FluidTankInfo> tanks) {
        if (to <= from) {
            return null;
        }
        List<String> ids = new ArrayList<>(to - from);
        for (int index = from; index < to; index++) {
            ids.add("t" + index);
        }
        Integer capacity = tanks != null && from < tanks.size() && tanks.get(from) != null ? tanks.get(from).capacity
            : null;
        return new SlotGroup(role, ids, null, capacity);
    }

    /**
     * 读一段物品槽的内容。
     *
     * <p>
     * 储物抽屉这类容器只肯按物品栈报数（最多 64），真实数量要问抽屉自己做校正，见
     * {@link DrawerReader}。
     *
     * @param tile      方块实体，用来问抽屉的真实数量
     * @param inventory 容器
     * @param start     起始槽号
     * @param count     槽位数量
     * @param out       写入目标
     */
    public static void readItems(TileEntity tile, IInventory inventory, int start, int count,
        Map<String, Content> out) {
        if (inventory == null) {
            return;
        }
        long[] counts = DrawerReader.counts(tile, inventory.getSizeInventory());
        for (int index = start; index < start + count; index++) {
            try {
                if (index < 0 || index >= inventory.getSizeInventory()) {
                    continue;
                }
                Content content = DrawerReader.truth(counts, index, Stacks.item(inventory.getStackInSlot(index)));
                if (content != null) {
                    out.put(String.valueOf(index), content);
                }
            } catch (RuntimeException ignored) {
                // 单个槽读失败不影响其余槽。
            }
        }
    }

    /**
     * 读一段流体罐的内容。
     *
     * @param tanks 罐信息
     * @param from  起止罐下标
     * @param to    结束罐下标（不含）
     * @param out   写入目标
     */
    public static void readFluids(List<FluidTankInfo> tanks, int from, int to, Map<String, Content> out) {
        if (tanks == null) {
            return;
        }
        for (int index = from; index < Math.min(to, tanks.size()); index++) {
            FluidTankInfo tank = tanks.get(index);
            if (tank == null) {
                continue;
            }
            Content content = Stacks.fluid(tank.fluid);
            if (content != null) {
                out.put("t" + index, content);
            }
        }
    }

    /**
     * 取一个方块的罐信息。
     *
     * @param tile 方块实体
     * @return 罐列表；不是流体容器或读失败时为空列表
     */
    public static List<FluidTankInfo> tanksOf(TileEntity tile) {
        if (!(tile instanceof IFluidHandler)) {
            return List.of();
        }
        try {
            FluidTankInfo[] tanks = ((IFluidHandler) tile).getTankInfo(ForgeDirection.UNKNOWN);
            if (tanks == null) {
                return List.of();
            }
            List<FluidTankInfo> list = new ArrayList<>(tanks.length);
            for (FluidTankInfo tank : tanks) {
                list.add(tank);
            }
            return list;
        } catch (RuntimeException e) {
            return List.of();
        }
    }

    /**
     * 容器的每格上限。
     *
     * @param inventory 容器
     * @return 上限；读不到时为 null
     */
    public static Integer limitOf(IInventory inventory) {
        if (inventory == null) {
            return null;
        }
        try {
            return inventory.getInventoryStackLimit();
        } catch (RuntimeException e) {
            return null;
        }
    }

    /**
     * 该槽是否为空。
     *
     * @param inventory 容器
     * @param slot      槽号
     * @return 空或越界时为 true
     */
    public static boolean isEmpty(IInventory inventory, int slot) {
        try {
            ItemStack stack = inventory.getStackInSlot(slot);
            return stack == null;
        } catch (RuntimeException e) {
            return true;
        }
    }
}

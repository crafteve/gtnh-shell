package io.github.gtnhshell.kernel.probe;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.tileentity.TileEntity;

import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.Content;

/**
 * 储物抽屉这类「一格存几千个」的容器：真实数量只能问模组自己的抽屉接口。
 *
 * <p>
 * 它们的 {@code IInventory.getStackInSlot} 走的是「一格一个物品栈」的老口径，返回的栈会被
 * {@code getMaxStackSize()}（通常 64）截断，于是库存里读到的永远是 64——拿走 64 再看还是 64，
 * 与实际不符。这不是读取端算错，而是数据源本身只肯按栈报数。
 *
 * <p>
 * 抽屉模组（Storage Drawers）对外有 {@code IDrawerGroup}：{@code getDrawerCount()} 给抽屉数，
 * {@code getDrawer(i)} 取一个抽屉，{@code getStoredItemCount()} 给这一格的真实数量。模组不在编译期
 * 依赖里，所以走反射；认不出来一律返回 null，调用方按原来的读法读，绝不猜一个数字上去。
 *
 * <p>
 * 只有「抽屉数与该容器槽数一一对应」时才认。压缩抽屉一格背后挂着好几个不同大小的子抽屉，
 * 按格取一个数会得出「一个铁块 = 1」这种误导，不如不认。
 */
public final class DrawerReader {

    /** 无参方法的查找缓存，含「找不到」这个结果，避免每个 tick 重试。 */
    private static final Map<Class<?>, Optional<Method>> NO_ARG = new ConcurrentHashMap<>();

    /** 单参方法的查找缓存。 */
    private static final Map<Class<?>, Optional<Method>> ONE_INT = new ConcurrentHashMap<>();

    private DrawerReader() {}

    /**
     * 读一个容器每一格的真实数量。
     *
     * @param tile  方块实体
     * @param slots 槽数，来自 {@code IInventory.getSizeInventory()}
     * @return 与槽位一一对应的数量；不是抽屉、或抽屉数对不上槽数时为 null
     */
    public static long[] counts(TileEntity tile, int slots) {
        if (tile == null || slots <= 0) {
            return null;
        }
        Integer drawers = intOf(noArg(tile, "getDrawerCount"), tile);
        if (drawers == null || drawers <= 0 || drawers != slots) {
            return null;
        }
        Method getDrawer = oneInt(tile, "getDrawer");
        if (getDrawer == null) {
            return null;
        }
        long[] counts = new long[slots];
        for (int slot = 0; slot < slots; slot++) {
            Object drawer;
            try {
                drawer = getDrawer.invoke(tile, slot);
            } catch (Throwable ignored) {
                return null;
            }
            Integer stored = intOf(noArg(drawer, "getStoredItemCount"), drawer);
            if (stored == null) {
                return null;
            }
            counts[slot] = stored;
        }
        return counts;
    }

    /**
     * 用真实数量替换读到的数量。
     *
     * @param counts  真实数量，可为 null（表示这不是抽屉）
     * @param slot    槽号
     * @param content 原内容，可为 null
     * @return 校正后的内容；不该校正时原样返回
     */
    public static Content truth(long[] counts, int slot, Content content) {
        if (counts == null || content == null || content.itemId() == null || slot < 0 || slot >= counts.length) {
            return content;
        }
        long count = counts[slot];
        // 抽屉报 0 但槽里有栈，说明两边口径又不一致了；宁可退回原读数，也不报一个 0。
        if (count <= 0L) {
            return content;
        }
        int capped = (int) Math.min(Integer.MAX_VALUE, count);
        if (content.count() != null && content.count() == capped) {
            return content;
        }
        return Content.item(content.itemId(), content.itemName(), capped, content.nbt());
    }

    /**
     * 调一个无参方法取整数。
     *
     * @param method 方法，可为 null
     * @param target 目标对象
     * @return 结果；方法不存在或出错时为 null
     */
    private static Integer intOf(Method method, Object target) {
        if (method == null || target == null) {
            return null;
        }
        try {
            Object value = method.invoke(target);
            return value instanceof Number number ? number.intValue() : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** 找一个无参方法。 */
    private static Method noArg(Object target, String name) {
        return NO_ARG.computeIfAbsent(target.getClass(), type -> find(type, name))
            .orElse(null);
    }

    /** 找一个单 int 参数的方法。 */
    private static Method oneInt(Object target, String name) {
        return ONE_INT.computeIfAbsent(target.getClass(), type -> find(type, name, int.class))
            .orElse(null);
    }

    /** 找方法，只认 public。 */
    private static Optional<Method> find(Class<?> type, String name, Class<?>... parameterTypes) {
        try {
            Method method = type.getMethod(name, parameterTypes);
            method.setAccessible(true);
            return Optional.of(method);
        } catch (Throwable ignored) {
            return Optional.empty();
        }
    }
}

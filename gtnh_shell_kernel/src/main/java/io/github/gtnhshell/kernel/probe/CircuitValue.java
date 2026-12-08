package io.github.gtnhshell.kernel.probe;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import gregtech.common.items.ItemIntegratedCircuit;

/**
 * 电路槽里物品的配置值：编程电路读 damage，旧式幽灵槽读 NBT。
 *
 * <p>
 * 同一个概念只能有一种读法：探针、搬运与配电路都走这里，不许各自实现一份。
 * 读不到时返回 null，不把「没有电路」和「电路是 0 号」混在一起。
 */
public final class CircuitValue {

    /** NBT 里的旧式配置键。 */
    private static final String CONFIGURATION_KEY = "configuration";

    private CircuitValue() {}

    /**
     * 读一个物品栈代表的电路号。
     *
     * @param stack 电路槽里的物品，可为 null
     * @return 电路号；空槽或不是电路时为 null
     */
    public static Integer of(ItemStack stack) {
        if (stack == null) {
            return null;
        }
        try {
            if (stack.getItem() instanceof ItemIntegratedCircuit) {
                return stack.getItemDamage();
            }
            NBTTagCompound tag = stack.getTagCompound();
            if (tag != null && tag.hasKey(CONFIGURATION_KEY)) {
                return tag.getInteger(CONFIGURATION_KEY);
            }
            return null;
        } catch (RuntimeException e) {
            return null;
        }
    }
}

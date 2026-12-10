package io.github.gtnhshell.kernel.probe;

import net.minecraft.inventory.IInventory;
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

    /**
     * 读一个电路槽：空槽给 0，只有真正读不到才给 null。
     *
     * <p>
     * 「没配电路」与「电路是 0 号」在 GT 里是同一件事（0 就是清空）。探针、回执与搬运都走这一条，
     * 空槽统一给 0，保证输出里能区分三态：没有 config 键 = 不支持电路槽；circuit=0 = 支持但空着；
     * circuit=N = 已配置。
     * </p>
     *
     * @param inventory 电路槽所在库存，可为 null
     * @param slot      槽位
     * @return 电路号；库存为空、槽位越界或读取异常时为 null
     */
    public static Integer readSlot(IInventory inventory, int slot) {
        if (inventory == null || slot < 0 || slot >= inventory.getSizeInventory()) {
            return null;
        }
        try {
            ItemStack stack = inventory.getStackInSlot(slot);
            return stack == null ? Integer.valueOf(0) : of(stack);
        } catch (RuntimeException error) {
            return null;
        }
    }
}

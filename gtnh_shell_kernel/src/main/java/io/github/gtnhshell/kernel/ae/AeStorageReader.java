package io.github.gtnhshell.kernel.ae;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.Fluid;

import appeng.api.storage.IMEMonitor;
import appeng.api.storage.data.IAEFluidStack;
import appeng.api.storage.data.IAEItemStack;
import appeng.api.storage.data.IItemList;
import io.github.gtnhshell.kernel.identity.ItemIds;
import io.github.gtnhshell.kernel.identity.NbtTokens;
import io.github.gtnhshell.kernel.inventory.InventoryEntry;
import io.github.gtnhshell.kernel.inventory.InventorySource;

/**
 * 读 ME 网络里的全部存储内容。
 *
 * <p>
 * 只看存储元件里现在有的东西：不报可合成量，也不校验安全终端的权限。网络离线时返回 null，
 * 由调用方翻译成 ae_offline——宁可明确报离线，也不返回过期缓存。
 *
 * <p>
 * AE 的物品堆栈自带 NBT，所以这里能给出真正的 token；同一 id 不同 NBT 会分成不同条目。
 */
public final class AeStorageReader {

    /** 网络来源的固定 id。 */
    public static final String SOURCE_ID = "ae";

    /** 网络来源的默认显示名。 */
    public static final String SOURCE_NAME = "ME 网络";

    private AeStorageReader() {}

    /**
     * 读一次网络存储。
     *
     * @param grid 控制台的网格节点
     * @param nbt  是否区分 NBT
     * @return 库存来源；网络不可用时为 null
     */
    public static InventorySource read(ConsoleGrid grid, boolean nbt) {
        if (grid == null || !grid.isOnline()) {
            return null;
        }
        var storage = grid.storage();
        if (storage == null) {
            return null;
        }
        Map<String, InventoryEntry> items = new LinkedHashMap<>();
        Map<String, InventoryEntry> fluids = new LinkedHashMap<>();
        IMEMonitor<IAEItemStack> itemMonitor = storage.getItemInventory();
        if (itemMonitor != null) {
            collectItems(itemMonitor.getStorageList(), items, nbt);
        }
        IMEMonitor<IAEFluidStack> fluidMonitor = storage.getFluidInventory();
        if (fluidMonitor != null) {
            collectFluids(fluidMonitor.getStorageList(), fluids, nbt);
        }
        return new InventorySource(
            SOURCE_ID,
            SOURCE_NAME,
            true,
            new ArrayList<>(items.values()),
            new ArrayList<>(fluids.values()));
    }

    /** 收集物品。 */
    private static void collectItems(IItemList<IAEItemStack> list, Map<String, InventoryEntry> out, boolean nbt) {
        if (list == null) {
            return;
        }
        for (IAEItemStack stack : list) {
            if (stack == null || stack.getItem() == null) {
                continue;
            }
            long count = stack.getStackSize();
            if (count <= 0) {
                continue;
            }
            String registry = String.valueOf(Item.itemRegistry.getNameForObject(stack.getItem()));
            String id = ItemIds.item(registry, stack.getItemDamage());
            String token = nbt ? tokenOf(stack) : null;
            merge(out, id, nameOf(stack), count, token);
        }
    }

    /** 收集流体。 */
    private static void collectFluids(IItemList<IAEFluidStack> list, Map<String, InventoryEntry> out, boolean nbt) {
        if (list == null) {
            return;
        }
        for (IAEFluidStack stack : list) {
            if (stack == null) {
                continue;
            }
            Fluid fluid = stack.getFluid();
            if (fluid == null) {
                continue;
            }
            long amount = stack.getStackSize();
            if (amount <= 0) {
                continue;
            }
            String id = ItemIds.fluid(fluid.getName());
            String name = fluid.getLocalizedName(stack.getFluidStack());
            // 流体没有 NBT，不存在按 NBT 拆组的问题。
            merge(out, id, name, amount, null);
        }
    }

    /** 同 id 同 NBT 的累加。 */
    private static void merge(Map<String, InventoryEntry> out, String id, String name, long count, String token) {
        String key = id + "|" + (token == null ? "" : token);
        InventoryEntry existing = out.get(key);
        if (existing == null) {
            out.put(key, new InventoryEntry(id, name, count, token, List.of()));
            return;
        }
        out.put(key, new InventoryEntry(id, name, existing.amount() + count, token, List.of()));
    }

    /** 物品的 NBT token；拿不到时为空。 */
    private static String tokenOf(IAEItemStack stack) {
        ItemStack raw = stack.getItemStack();
        return raw == null ? null : NbtTokens.of(raw.getTagCompound());
    }

    /**
     * 物品显示名。
     *
     * <p>
     * 必须走 {@code ItemStack.getDisplayName()}：AE 堆栈自己的 {@code getLocalizedName()}
     * 对 GT 的元物品只会给出未翻译的键（gt.metaitem.01.name），看起来像坏数据。
     */
    private static String nameOf(IAEItemStack stack) {
        ItemStack raw = stack.getItemStack();
        if (raw != null) {
            try {
                String name = raw.getDisplayName();
                if (name != null && !name.isEmpty()) {
                    return name;
                }
            } catch (RuntimeException ignored) {
                // 个别物品取名字会炸，退回 AE 自带的名字。
            }
        }
        String localized = stack.getLocalizedName();
        if (localized != null && !localized.isEmpty()) {
            return localized;
        }
        String display = stack.getDisplayName();
        return display == null ? "unknown" : display;
    }
}

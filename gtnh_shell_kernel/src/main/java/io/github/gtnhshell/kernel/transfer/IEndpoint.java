package io.github.gtnhshell.kernel.transfer;

import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;

/**
 * 一个可读写的端点：箱子、机器、多方块的某个仓，或者 ME 网络。
 *
 * <p>
 * 编号参照 GT 与 Forge 的接口习惯（IGregTechTileEntity、IFluidHandler）。只定义「能读成什么样、
 * 能怎么取放」，业务顺序归 {@link MoveExecutor}。
 *
 * <p>
 * 取放一律按位置键寻址，不传方块实体——清单因此可以纯数据化，执行时再按键找回位置。
 */
public interface IEndpoint {

    /**
     * 端点 id。
     *
     * @return 绑定 id 或 ae
     */
    String id();

    /**
     * 显示名。
     *
     * @return 名字
     */
    String name();

    /**
     * 读成纯数据视图。
     *
     * @param request  搬运请求
     * @param asTarget 作为目标读（只看能放的位置）还是作为来源读（只看能取的位置）
     * @return 视图；读不到时 {@code loaded} 为 false 并带失败码
     */
    EndpointView view(MoveRequest request, boolean asTarget);

    /**
     * 取物品。
     *
     * @param request 请求，ME 网络没有槽，只能靠它知道要取什么
     * @param key     位置键
     * @param amount  数量
     * @return 取到的栈；取不到时为 null
     */
    ItemStack take(MoveRequest request, String key, int amount);

    /**
     * 放物品。
     *
     * @param key   位置键
     * @param stack 物品栈
     * @return 实际放进去的数量
     */
    int put(String key, ItemStack stack);

    /**
     * 取流体。
     *
     * @param request 请求
     * @param key     位置键
     * @param amount  数量（mB）
     * @return 取到的流体栈；取不到时为 null
     */
    FluidStack takeFluid(MoveRequest request, String key, int amount);

    /**
     * 放流体。
     *
     * @param key   位置键
     * @param stack 流体栈
     * @return 实际放进去的量（mB）
     */
    int putFluid(String key, FluidStack stack);
}

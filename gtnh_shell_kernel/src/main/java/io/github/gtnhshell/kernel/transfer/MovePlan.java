package io.github.gtnhshell.kernel.transfer;

import java.util.List;

/**
 * 一次搬运的计划：先算清楚能搬多少、每一份从哪个位置到哪个位置。
 *
 * <p>
 * 规划是纯计算，执行只照单办事。失败时 {@code steps} 为空且 {@code failureCode} 有值——严格模式下
 * 「算不够就一件都不搬」，所以不会出现「有一半步骤但整单算失败」的形态。
 *
 * @param itemId      契约 id
 * @param fluid       是流体还是物品
 * @param available   来源里能给出多少
 * @param capacity    目标还能收多少
 * @param willMove    这单实际搬多少
 * @param failureCode 失败码；成功时为 null
 * @param steps       清单
 * @param hatchColors 颜色冲突时可选的仓与颜色；其它情况为空
 */
public record MovePlan(String itemId, boolean fluid, long available, long capacity, long willMove, String failureCode,
    List<Step> steps, List<HatchColor> hatchColors) {

    /**
     * 一步：从哪个位置取多少，放到哪个位置。
     *
     * @param fromKey 来源位置键；来源是 ME 网络时为 ae
     * @param toKey   目标位置键；目标是 ME 网络时为 ae
     * @param amount  数量；物品按件、流体按 mB
     * @param nbt     NBT token，没有时为 null
     */
    public record Step(String fromKey, String toKey, long amount, String nbt) {}

    /**
     * 造一张成功的计划。
     *
     * @param request   请求
     * @param available 可用量
     * @param capacity  目标容量
     * @param willMove  实际搬运量
     * @param steps     清单
     * @return 计划
     */
    public static MovePlan ok(MoveRequest request, long available, long capacity, long willMove, List<Step> steps) {
        return new MovePlan(request.itemId(), request.fluid(), available, capacity, willMove, null, steps, List.of());
    }

    /**
     * 造一张失败的计划。
     *
     * @param request     请求
     * @param available   可用量
     * @param capacity    目标容量
     * @param failureCode 失败码
     * @return 计划
     */
    public static MovePlan fail(MoveRequest request, long available, long capacity, String failureCode) {
        return fail(request, available, capacity, failureCode, List.of());
    }

    /**
     * 造一张带颜色冲突候选的失败计划。
     *
     * @param request     请求
     * @param available   可用量
     * @param capacity    目标容量
     * @param failureCode 失败码
     * @param hatchColors 可选的仓与颜色
     * @return 计划
     */
    public static MovePlan fail(MoveRequest request, long available, long capacity, String failureCode,
        List<HatchColor> hatchColors) {
        return new MovePlan(
            request.itemId(),
            request.fluid(),
            available,
            capacity,
            0L,
            failureCode,
            List.of(),
            hatchColors);
    }

    /**
     * 是否成功。
     *
     * @return 成功为 true
     */
    public boolean ok() {
        return failureCode == null;
    }
}

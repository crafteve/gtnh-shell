package io.github.gtnhshell.kernel.transfer;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import io.github.gtnhshell.kernel.console.TileConsole;
import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.Content;

/**
 * 一次完整搬运：解析端点、读视图、算计划、执行、返回结构化结果。
 *
 * <p>
 * 参数解析与回执拼装归调用方；这里只做「给定请求，把东西搬过去」这一件事。
 * 搬运操作器与清场操作器共用，保证校验、规划、执行只写一份。
 */
public final class MoveStep {

    private MoveStep() {}

    /**
     * 执行一次搬运。
     *
     * @param console 控制台
     * @param request 请求
     * @return 结构化结果；失败码在结果里，不抛异常
     */
    public static MoveStepResult run(TileConsole console, MoveRequest request) {
        IEndpoint from = Endpoints.of(request.fromId(), console);
        IEndpoint to = Endpoints.of(request.toId(), console);
        if (from == null || to == null) {
            return MoveStepResult.doomed(request, "bad_target");
        }
        EndpointView fromView = from.view(request, false);
        EndpointView toView = to.view(request, true);
        if (!isEmpty(request.fromKey()) && !hasPosition(fromView, request.fromKey())) {
            return MoveStepResult.doomed(request, "bad_slot");
        }
        if (!isEmpty(request.toKey()) && !hasPosition(toView, request.toKey())) {
            return MoveStepResult.doomed(request, "bad_slot");
        }
        fromView = MovePlanner.restrict(fromView, request.fromKey());
        toView = MovePlanner.restrict(toView, request.toKey());
        MovePlan plan = MovePlanner.plan(fromView, toView, request);
        if (!plan.ok()) {
            return MoveStepResult.planned(request, plan, fromView, toView);
        }
        MoveResult result = MoveExecutor.run(plan, request, from, to);
        return MoveStepResult.executed(request, plan, result, fromView, toView);
    }

    /**
     * 取物品显示名；找不到时返回 null。
     *
     * @param view    视图
     * @param request 请求
     * @return 显示名
     */
    public static String itemName(EndpointView view, MoveRequest request) {
        if (view == null) {
            return null;
        }
        String wanted = request.itemId();
        for (EndpointView.Position position : view.positions()) {
            Content content = position.content();
            if (content == null) {
                continue;
            }
            String id = content.itemId() != null ? content.itemId() : content.fluidId();
            if (id == null || !id.equals(wanted)) {
                continue;
            }
            String name = content.itemId() != null ? content.itemName() : content.fluidName();
            if (name != null && !name.isEmpty()) {
                return name;
            }
        }
        return null;
    }

    /**
     * 取物品自身的最大叠数。
     *
     * @param itemId 契约 id
     * @return 最大叠数；不是物品或查不到时为 null
     */
    public static Integer maxStackOf(String itemId) {
        if (itemId == null || !itemId.startsWith("item:")) {
            return null;
        }
        String rest = itemId.substring("item:".length());
        int colon = rest.lastIndexOf(':');
        if (colon <= 0) {
            return null;
        }
        String registry = rest.substring(0, colon);
        int meta;
        try {
            meta = Integer.parseInt(rest.substring(colon + 1));
        } catch (RuntimeException e) {
            return null;
        }
        Object item = Item.itemRegistry.getObject(registry);
        if (!(item instanceof Item)) {
            return null;
        }
        return Math.max(1, new ItemStack((Item) item, 1, meta).getMaxStackSize());
    }

    /** 视图里有没有这个位置键。 */
    private static boolean hasPosition(EndpointView view, String key) {
        for (EndpointView.Position position : view.positions()) {
            if (position.key()
                .equals(key)) {
                return true;
            }
        }
        return false;
    }

    /** 位置键是否为空。 */
    private static boolean isEmpty(String value) {
        return value == null || value.isEmpty();
    }
}

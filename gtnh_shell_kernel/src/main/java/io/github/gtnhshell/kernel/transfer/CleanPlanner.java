package io.github.gtnhshell.kernel.transfer;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.Content;

/**
 * 清场的纯逻辑：预检、变多检测、选下一种内容、按目标容量分配。
 *
 * <p>
 * 不碰世界也不碰游戏对象，容量由调用方先问好再传进来，因此可以直接单测。
 */
public final class CleanPlanner {

    private CleanPlanner() {}

    /**
     * 内容的稳定键：同 id 同 NBT 的物品是一种，流体按 id 分。
     *
     * @param content 内容
     * @return 键
     */
    public static String keyOf(Content content) {
        if (content == null) {
            return "?";
        }
        if (content.itemId() != null) {
            String nbt = content.nbt();
            return "i:" + content.itemId() + "|" + (nbt == null ? "" : nbt);
        }
        return "f:" + content.fluidId();
    }

    /**
     * 内容的数量：物品按件，流体按 mB。
     *
     * @param content 内容
     * @return 数量
     */
    public static long amountOf(Content content) {
        if (content == null) {
            return 0L;
        }
        return content.itemId() != null ? content.count() : content.amount();
    }

    /**
     * 限额预检。
     *
     * @param contents 聚合后的内容
     * @param limits   限额
     * @return 失败码；通过时为 null
     */
    public static String precheck(Map<String, Content> contents, CleanLimits limits) {
        if (contents.size() > limits.kindsLimit()) {
            return "too_many_kinds";
        }
        for (Content content : contents.values()) {
            if (content.itemId() != null && amountOf(content) > limits.maxItem()) {
                return "too_much_item";
            }
            if (content.fluidId() != null && amountOf(content) > limits.maxFluid()) {
                return "too_much_fluid";
            }
        }
        return null;
    }

    /**
     * 变多检测：当前内容比上一次的剩余量多，或出现新内容，都算外部补料。
     *
     * @param current  当前内容
     * @param expected 上一次搬完后的剩余量；为空表示还没有基准
     * @return 失败码；正常时为 null
     */
    public static String increased(Map<String, Content> current, Map<String, Long> expected) {
        if (expected.isEmpty()) {
            return null;
        }
        for (Map.Entry<String, Content> entry : current.entrySet()) {
            Long previous = expected.get(entry.getKey());
            long now = amountOf(entry.getValue());
            if (previous == null || now > previous) {
                return "source_increased";
            }
        }
        return null;
    }

    /**
     * 取下一个要搬的内容键；没有内容时返回 null。
     *
     * @param contents 内容
     * @return 键
     */
    public static String pick(Map<String, Content> contents) {
        for (String key : contents.keySet()) {
            return key;
        }
        return null;
    }

    /**
     * 把当前内容按目标顺序分配：取第一个还能收的目标，最多搬 min(剩余, 容量)。
     *
     * @param amount     剩余量
     * @param capacities 目标容量，按优先顺序
     * @return 分配；一个都收不下时为 null
     */
    public static Allocation allocate(long amount, List<TargetCapacity> capacities) {
        for (TargetCapacity target : capacities) {
            if (target.capacity() > 0L) {
                return new Allocation(target.targetId(), Math.min(amount, target.capacity()));
            }
        }
        return null;
    }

    /**
     * 把内容按 key 聚合成总数。
     *
     * @param contents 逐槽内容
     * @return 键到聚合内容
     */
    public static LinkedHashMap<String, Content> aggregate(List<Content> contents) {
        LinkedHashMap<String, Content> result = new LinkedHashMap<>();
        for (Content content : contents) {
            if (content == null) {
                continue;
            }
            String key = keyOf(content);
            Content previous = result.get(key);
            if (previous == null) {
                result.put(key, content);
            } else {
                result.put(key, add(previous, content));
            }
        }
        return result;
    }

    /**
     * 从聚合内容里扣掉已搬走的量。
     *
     * @param current 内容
     * @param key     键
     * @param moved   已搬走量
     */
    public static void subtract(Map<String, Content> current, String key, long moved) {
        Content content = current.get(key);
        if (content == null) {
            return;
        }
        long left = amountOf(content) - moved;
        if (left <= 0L) {
            current.remove(key);
            return;
        }
        current.put(key, withAmount(content, left));
    }

    /**
     * 把聚合内容写成「键到剩余量」的快照。
     *
     * @param contents 内容
     * @return 剩余量表
     */
    public static Map<String, Long> amounts(Map<String, Content> contents) {
        Map<String, Long> result = new LinkedHashMap<>();
        for (Map.Entry<String, Content> entry : contents.entrySet()) {
            result.put(entry.getKey(), amountOf(entry.getValue()));
        }
        return result;
    }

    /** 两个同种内容相加。 */
    private static Content add(Content left, Content right) {
        return withAmount(left, amountOf(left) + amountOf(right));
    }

    /** 换成指定数量，保留其余字段。 */
    private static Content withAmount(Content content, long amount) {
        if (content.itemId() != null) {
            return Content.item(content.itemId(), content.itemName(), (int) amount, content.nbt());
        }
        return Content.fluid(content.fluidId(), content.fluidName(), (int) amount);
    }

    /**
     * 一个目标对一种内容的容量。
     *
     * @param targetId 目标 id
     * @param capacity 还能收多少
     */
    public record TargetCapacity(String targetId, long capacity) {}

    /**
     * 一次分配结果。
     *
     * @param targetId 目标 id
     * @param amount   搬多少
     */
    public record Allocation(String targetId, long amount) {}
}

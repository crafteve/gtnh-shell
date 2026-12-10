package io.github.gtnhshell.kernel.transfer;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.Content;

/**
 * 值守收产物的账本：按 id 汇总已收与名单外产物，并统计 expect 命中情况。
 *
 * <p>
 * 记账口径是「笔」而不是「件」：expect 要回答的是「配方到底做对没有」，一件主产物就算命中一次。
 * 名单外的产物照收不误（防堵机），只是单独记账，绝不因为不认识就拦下来。
 *
 * <p>
 * 不碰世界也不碰游戏对象，可直接单测。
 */
public final class CollectTally {

    /** 配置的 expect 名单；空表示不检查。 */
    private final Set<String> expect;

    /** 已收：键到行，保持首次出现的顺序。 */
    private final Map<String, Row> collected = new LinkedHashMap<>();

    /** 名单外：键到行，同样保持顺序。 */
    private final Map<String, Row> unexpected = new LinkedHashMap<>();

    /** 命中笔数。 */
    private int hit;

    /** 未命中笔数。 */
    private int miss;

    /**
     * 造一个账本。
     *
     * @param expect expect 名单，可为空
     */
    public CollectTally(List<String> expect) {
        this.expect = new LinkedHashSet<>(expect);
    }

    /**
     * 一份 expect 名单是否与通道兼容。
     *
     * <p>
     * {@code item:} 前缀要求能收物品，{@code fluid:} 要求能收流体，其它写法一律不认——
     * 名单里的项目永远不会出现在产物里，等于悄悄关掉了这道检查，必须在参数校验时就拒绝。
     *
     * @param expect 名单
     * @param items  是否收物品
     * @param fluids 是否收流体
     * @return 兼容为 true
     */
    public static boolean compatible(List<String> expect, boolean items, boolean fluids) {
        for (String id : expect) {
            if (id == null || id.isEmpty()) {
                return false;
            }
            boolean item = id.startsWith("item:");
            boolean fluid = id.startsWith("fluid:");
            if (!item && !fluid) {
                return false;
            }
            if (item && !items) {
                return false;
            }
            if (fluid && !fluids) {
                return false;
            }
        }
        return true;
    }

    /**
     * 记一笔。
     *
     * @param content 内容
     * @param count   实际搬走的量：物品按件，流体按 mB
     */
    public void add(Content content, long count) {
        if (content == null || count <= 0L) {
            return;
        }
        boolean fluid = content.fluidId() != null;
        String id = fluid ? content.fluidId() : content.itemId();
        if (id == null) {
            return;
        }
        // expect 只按 id 比对：同一件东西换了 NBT 也还是它，不能因为 NBT 不同就算「没做对」。
        boolean matched = expect.isEmpty() || expect.contains(id);
        if (!expect.isEmpty()) {
            if (matched) {
                hit++;
            } else {
                miss++;
            }
        }
        String kind = fluid ? "fluid" : "item";
        String key = kind + "|" + id;
        Map<String, Row> target = matched ? collected : unexpected;
        Row previous = target.get(key);
        long total = previous == null ? count : previous.count() + count;
        target.put(key, new Row(kind, id, fluid ? content.fluidName() : content.itemName(), total));
    }

    /**
     * 把一批内容按 id 汇总成账目行，不参与 expect 计数。
     *
     * <p>
     * 只给回执的输入快照用：那边没有「做没做对」的语义，只需要「还剩什么、各多少」。
     * 顺序按首次出现，跨槽同 id 相加。
     *
     * @param contents 内容，可为 null 项
     * @return 账目行
     */
    public static List<Row> rowsOf(List<Content> contents) {
        Map<String, Row> rows = new LinkedHashMap<>();
        if (contents == null) {
            return List.of();
        }
        for (Content content : contents) {
            if (content == null) {
                continue;
            }
            boolean fluid = content.fluidId() != null;
            String id = fluid ? content.fluidId() : content.itemId();
            if (id == null) {
                continue;
            }
            long count = fluid ? content.amount() : content.count();
            if (count <= 0L) {
                continue;
            }
            String kind = fluid ? "fluid" : "item";
            String key = kind + "|" + id;
            Row previous = rows.get(key);
            rows.put(
                key,
                new Row(
                    kind,
                    id,
                    fluid ? content.fluidName() : content.itemName(),
                    previous == null ? count : previous.count() + count));
        }
        return List.copyOf(rows.values());
    }

    /**
     * 已收清单。
     *
     * @return 不可变清单，按首次出现顺序
     */
    public List<Row> collected() {
        return List.copyOf(collected.values());
    }

    /**
     * 名单外清单。
     *
     * @return 不可变清单，按首次出现顺序
     */
    public List<Row> unexpected() {
        return List.copyOf(unexpected.values());
    }

    /**
     * 命中笔数。
     *
     * @return 笔数
     */
    public int expectHit() {
        return hit;
    }

    /**
     * 未命中笔数。
     *
     * @return 笔数
     */
    public int expectMiss() {
        return miss;
    }

    /**
     * 是否配置了 expect 名单。
     *
     * @return 配置了为 true
     */
    public boolean expectActive() {
        return !expect.isEmpty();
    }

    /**
     * 一条账目。
     *
     * @param kind  内容类型：item / fluid
     * @param id    契约 id
     * @param name  显示名，可为 null
     * @param count 累计量：物品按件，流体按 mB
     */
    public record Row(String kind, String id, String name, long count) {}
}

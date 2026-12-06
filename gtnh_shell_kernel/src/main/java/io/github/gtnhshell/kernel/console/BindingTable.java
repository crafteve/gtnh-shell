package io.github.gtnhshell.kernel.console;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 一个控制台的绑定表：名字与坐标双向索引。
 *
 * <p>
 * 名字在控制台内唯一，坐标同样唯一——一个坐标只允许一条绑定，所以重复绑定同一台机器是幂等的前提。
 * 两个方向都要能 O(1) 查：用工单里的名字找坐标，用鼠标指着的坐标找名字。
 *
 * <p>
 * 表带一个 {@code version}，任何改动都让它自增；客户端渲染器只比较这个数字来决定要不要重建显示列表，
 * 不必每帧比对整张表。
 *
 * <p>
 * 不碰任何游戏类，纯内存结构，可以脱离游戏直接跑单元测试；存档读写交给 {@link BindingNbt}。
 */
public final class BindingTable {

    /** 单个控制台允许的最大绑定数，防止 NBT 无上限膨胀。 */
    public static final int MAX_BINDINGS = 256;

    /** 按插入顺序保存，渲染与输出都依赖这个顺序，结果可预测。 */
    private final List<Binding> ordered = new ArrayList<>();

    /** 只读视图，避免每次取表都重新包一层。 */
    private final List<Binding> orderedView = Collections.unmodifiableList(ordered);

    /** 名字到绑定。 */
    private final Map<String, Binding> byName = new HashMap<>();

    /** 坐标到名字。 */
    private final Map<Pos, String> byPos = new HashMap<>();

    /** 改动计数，只在真正发生增删时自增。 */
    private int version;

    /**
     * 当前版本号，供缓存判断是否失效。
     *
     * @return 版本号
     */
    public int version() {
        return version;
    }

    /**
     * 当前绑定条数。
     *
     * @return 条数
     */
    public int size() {
        return ordered.size();
    }

    /**
     * 是否已经达到上限。
     *
     * @return 满了为 true
     */
    public boolean isFull() {
        return ordered.size() >= MAX_BINDINGS;
    }

    /**
     * 按插入顺序返回全部绑定。
     *
     * @return 只读列表
     */
    public List<Binding> all() {
        return orderedView;
    }

    /**
     * 按名字查绑定。
     *
     * @param name 名字
     * @return 绑定；没有时为 null
     */
    public Binding byName(String name) {
        return name == null ? null : byName.get(name);
    }

    /**
     * 按坐标查绑定。
     *
     * @param dim 维度 id
     * @param x   方块坐标
     * @param y   方块坐标
     * @param z   方块坐标
     * @return 绑定；没有时为 null
     */
    public Binding at(int dim, int x, int y, int z) {
        String name = byPos.get(new Pos(dim, x, y, z));
        return name == null ? null : byName.get(name);
    }

    /**
     * 名字是否已被占用。
     *
     * @param name 名字
     * @return 占用为 true
     */
    public boolean nameTaken(String name) {
        return byName.containsKey(name);
    }

    /**
     * 在基名之后分配一个当前空缺的序号。
     *
     * <p>
     * 规则是按空缺取而不是最大号加一：从 1 开始逐个试，第一个没被占用的就是结果。所以
     * {@code a-1}、{@code a-3} 存在时新名字是 {@code a-2}，中间的空位会被复用。
     *
     * @param base 基名，调用方保证非空
     * @return 未被占用的名字
     */
    public String allocate(String base) {
        int serial = 1;
        while (byName.containsKey(base + "-" + serial)) {
            serial++;
        }
        return base + "-" + serial;
    }

    /**
     * 新增一条绑定。
     *
     * <p>
     * 名字重复、坐标重复、表已满、名字为空都直接拒绝，不做任何修改。
     *
     * @param binding 绑定
     * @return 真正加进去时为 true
     */
    public boolean add(Binding binding) {
        if (binding == null || binding.name() == null
            || binding.name()
                .isEmpty()) {
            return false;
        }
        if (isFull() || byName.containsKey(binding.name())) {
            return false;
        }
        Pos pos = new Pos(binding.dim(), binding.x(), binding.y(), binding.z());
        if (byPos.containsKey(pos)) {
            return false;
        }
        ordered.add(binding);
        byName.put(binding.name(), binding);
        byPos.put(pos, binding.name());
        version++;
        return true;
    }

    /**
     * 按坐标删除绑定，名字与坐标同时释放。
     *
     * @param dim 维度 id
     * @param x   方块坐标
     * @param y   方块坐标
     * @param z   方块坐标
     * @return 被删除的绑定；本来就没有时为 null
     */
    public Binding removeAt(int dim, int x, int y, int z) {
        String name = byPos.remove(new Pos(dim, x, y, z));
        if (name == null) {
            return null;
        }
        Binding removed = byName.remove(name);
        if (removed != null) {
            ordered.remove(removed);
            version++;
        }
        return removed;
    }

    /** 清空整张表并推进版本，读存档前用。 */
    public void clear() {
        ordered.clear();
        byName.clear();
        byPos.clear();
        version++;
    }

    /**
     * 坐标键。
     *
     * @param dim 维度 id
     * @param x   方块坐标
     * @param y   方块坐标
     * @param z   方块坐标
     */
    private record Pos(int dim, int x, int y, int z) {}
}

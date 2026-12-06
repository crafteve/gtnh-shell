package io.github.gtnhshell.kernel.console;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 一个控制台的绑定表：id 与坐标双向索引。
 *
 * <p>
 * id 在控制台内唯一，坐标同样唯一——一个坐标只允许一条绑定，所以重复绑定同一台机器是幂等的前提。
 * 两个方向都要能 O(1) 查：工单里的 id 找坐标，鼠标指着的坐标找 id。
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

    /** id 到绑定。 */
    private final Map<String, Binding> byId = new HashMap<>();

    /** 坐标到 id。 */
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
     * 按 id 查绑定。
     *
     * @param id 绑定 id
     * @return 绑定；没有时为 null
     */
    public Binding byId(String id) {
        return id == null ? null : byId.get(id);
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
        String id = byPos.get(new Pos(dim, x, y, z));
        return id == null ? null : byId.get(id);
    }

    /**
     * 新增一条绑定。
     *
     * <p>
     * id 重复、坐标重复、表已满、id 为空都直接拒绝，不做任何修改。
     *
     * @param binding 绑定
     * @return 真正加进去时为 true
     */
    public boolean add(Binding binding) {
        if (binding == null || binding.id() == null
            || binding.id()
                .isEmpty()) {
            return false;
        }
        if (isFull() || byId.containsKey(binding.id())) {
            return false;
        }
        Pos pos = new Pos(binding.dim(), binding.x(), binding.y(), binding.z());
        if (byPos.containsKey(pos)) {
            return false;
        }
        ordered.add(binding);
        byId.put(binding.id(), binding);
        byPos.put(pos, binding.id());
        version++;
        return true;
    }

    /**
     * 按坐标删除绑定，id 与坐标同时释放。
     *
     * @param dim 维度 id
     * @param x   方块坐标
     * @param y   方块坐标
     * @param z   方块坐标
     * @return 被删除的绑定；本来就没有时为 null
     */
    public Binding removeAt(int dim, int x, int y, int z) {
        String id = byPos.remove(new Pos(dim, x, y, z));
        if (id == null) {
            return null;
        }
        Binding removed = byId.remove(id);
        if (removed != null) {
            ordered.remove(removed);
            version++;
        }
        return removed;
    }

    /** 清空整张表并推进版本，读存档前用。 */
    public void clear() {
        ordered.clear();
        byId.clear();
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

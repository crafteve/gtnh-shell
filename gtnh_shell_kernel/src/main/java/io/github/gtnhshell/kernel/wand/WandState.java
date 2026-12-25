package io.github.gtnhshell.kernel.wand;

import java.util.ArrayList;
import java.util.List;

import io.github.gtnhshell.kernel.console.Binding;

/**
 * 绑定杖要显示的配对控制台快照：令牌、位置、是否可用、绑定表版本与全部绑定。
 *
 * <p>
 * 这是纯数据：服务端从控制台当前绑定表现做一份，客户端只拿它做提示与高亮，不反向修改绑定表。
 * 有了它，玩家和控制台不在同一个维度、客户端看不到那个方块实体时，也能显示同样的绑定数量和目标。
 *
 * @param consoleId 配对控制台的令牌
 * @param available 控制台此刻是否已加载且实例仍有效
 * @param dim       控制台所在维度 id
 * @param x         控制台坐标 x
 * @param y         控制台坐标 y
 * @param z         控制台坐标 z
 * @param revision  服务端绑定表的版本号
 * @param bindings  全部绑定，按绑定表的插入顺序
 */
public record WandState(String consoleId, boolean available, int dim, int x, int y, int z, int revision,
    List<Binding> bindings) {

    /** 规整空值并复制绑定列表，避免快照被外部修改。 */
    public WandState {
        consoleId = consoleId == null ? "" : consoleId;
        bindings = bindings == null ? List.of() : List.copyOf(bindings);
    }

    /**
     * 造一个「控制台不可用」的快照。
     *
     * @param consoleId 配对控制台的令牌
     * @param dim       控制台所在维度 id
     * @param x         控制台坐标 x
     * @param y         控制台坐标 y
     * @param z         控制台坐标 z
     * @return 不可用、没有绑定的快照
     */
    public static WandState unavailable(String consoleId, int dim, int x, int y, int z) {
        return new WandState(consoleId, false, dim, x, y, z, 0, List.of());
    }

    /**
     * 当前维度里的绑定目标，按原插入顺序返回。
     *
     * @param dimensionId 玩家当前所在维度的 id
     * @return 只属于该维度的绑定；没有时为空列表
     */
    public List<Binding> bindingsIn(int dimensionId) {
        List<Binding> visible = new ArrayList<>();
        for (Binding binding : bindings) {
            if (binding.dim() == dimensionId) {
                visible.add(binding);
            }
        }
        return List.copyOf(visible);
    }

    /**
     * 是否仍是这把杖配对的同一张快照。
     *
     * @param expectedId  杖上保存的控制台令牌
     * @param expectedDim 杖上保存的控制台维度 id
     * @param expectedX   杖上保存的控制台坐标 x
     * @param expectedY   杖上保存的控制台坐标 y
     * @param expectedZ   杖上保存的控制台坐标 z
     * @return 令牌、维度、坐标全部一致时为 true
     */
    public boolean matches(String expectedId, int expectedDim, int expectedX, int expectedY, int expectedZ) {
        return consoleId.equals(expectedId) && dim == expectedDim && x == expectedX && y == expectedY && z == expectedZ;
    }
}

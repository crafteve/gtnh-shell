package io.github.gtnhshell.kernel.transfer;

import java.util.List;

import io.github.gtnhshell.kernel.probe.snapshot.BlockSnapshot.Content;

/**
 * 一个端点的纯数据视图：它有哪些位置、每个位置装了什么、还能装多少。
 *
 * <p>
 * 搬运的账全在这个视图上算，规划层只认这里的数据，不碰世界，可以直接单测。
 *
 * <p>
 * 位置对物品是槽、对流体是罐；ME 网络只有一个合成位置（键固定为 {@code ae}），它的容量由端点
 * 自己模拟注入问出来，调用方不用关心。
 *
 * @param id          端点 id，绑定方块为 b-xxxxxxxx，ME 网络为 ae
 * @param name        显示名
 * @param loaded      是否读得到；false 时位置为空，原因见 {@code failureCode}
 * @param failureCode 读不到的原因，读得到时为 null
 * @param multiblock  是否多方块（只有它的仓参与染色投料规则）
 * @param positions   位置列表
 */
public record EndpointView(String id, String name, boolean loaded, String failureCode, boolean multiblock,
    List<Position> positions) {

    /**
     * 旧调用方的构造入口：不是多方块，不参与染色投料规则。
     *
     * @param id          端点 id
     * @param name        显示名
     * @param loaded      是否读得到
     * @param failureCode 读不到的原因
     * @param positions   位置列表
     */
    public EndpointView(String id, String name, boolean loaded, String failureCode, List<Position> positions) {
        this(id, name, loaded, failureCode, false, positions);
    }

    /**
     * 一个可读可写的位置。
     *
     * @param key        位置键：物品为 3 或 h1:3，流体为 0 或 h1:t0，ME 网络为 ae
     * @param fluid      是流体罐还是物品槽
     * @param existing   与本次请求匹配的现有量；不匹配时为 0
     * @param capacity   还能再放多少同类东西
     * @param stackLimit 槽位自身每格上限，流体为 0
     * @param content    位置里当前装的东西；空位置为 null
     * @param color      所属仓的规范颜色名；不参与染色规则时为 null
     */
    public record Position(String key, boolean fluid, long existing, long capacity, int stackLimit, Content content,
        String color) {

        /**
         * 旧调用方的构造入口：不带仓颜色，不参与染色匹配。
         *
         * @param key        位置键
         * @param fluid      是流体罐还是物品槽
         * @param existing   匹配的现有量
         * @param capacity   还能放多少
         * @param stackLimit 每格上限
         * @param content    当前内容
         */
        public Position(String key, boolean fluid, long existing, long capacity, int stackLimit, Content content) {
            this(key, fluid, existing, capacity, stackLimit, content, null);
        }
    }

    /**
     * 物品位置。
     *
     * @param key        位置键
     * @param existing   匹配的现有量
     * @param capacity   还能放多少
     * @param stackLimit 每格上限
     * @param content    当前内容
     * @return 位置
     */
    public static Position item(String key, long existing, long capacity, int stackLimit, Content content) {
        return item(key, existing, capacity, stackLimit, content, null);
    }

    /**
     * 带仓颜色的物品位置。
     *
     * @param key        位置键
     * @param existing   匹配的现有量
     * @param capacity   还能放多少
     * @param stackLimit 每格上限
     * @param content    当前内容
     * @param color      所属仓的规范颜色名
     * @return 位置
     */
    public static Position item(String key, long existing, long capacity, int stackLimit, Content content,
        String color) {
        return new Position(key, false, existing, capacity, stackLimit, content, color);
    }

    /**
     * 流体位置。
     *
     * @param key      位置键
     * @param existing 匹配的现有量
     * @param capacity 还能装多少
     * @param content  当前内容
     * @return 位置
     */
    public static Position fluid(String key, long existing, long capacity, Content content) {
        return fluid(key, existing, capacity, content, null);
    }

    /**
     * 带仓颜色的流体位置。
     *
     * @param key      位置键
     * @param existing 匹配的现有量
     * @param capacity 还能装多少
     * @param content  当前内容
     * @param color    所属仓的规范颜色名
     * @return 位置
     */
    public static Position fluid(String key, long existing, long capacity, Content content, String color) {
        return new Position(key, true, existing, capacity, 0, content, color);
    }

    /**
     * 读不到时的视图。
     *
     * @param id     端点 id
     * @param name   显示名
     * @param reason 失败码
     * @return 视图
     */
    public static EndpointView missing(String id, String name, String reason) {
        return new EndpointView(id, name, false, reason, false, List.of());
    }
}

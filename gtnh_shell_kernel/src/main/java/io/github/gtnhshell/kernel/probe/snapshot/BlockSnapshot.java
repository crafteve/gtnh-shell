package io.github.gtnhshell.kernel.probe.snapshot;

import java.util.List;
import java.util.Map;

/**
 * 一次探测的全部结果。
 *
 * <p>
 * 这里全是不可变的值：没有方块实体、没有物品实例、没有任何游戏类。采集层负责把方块读成这份
 * 快照，投影层负责把快照写成 JSON，两边都可以脱离游戏单独跑测试。
 *
 * <p>
 * 不适用的部分给 null：容器没有 state，单方块没有 hatches。读不到的部分由采集层写成
 * "unknown"，两者含义不同，不能在投影层混用。
 *
 * @param target          探测目标
 * @param block           方块本身
 * @param coverage        了解程度
 * @param tier            电压等级
 * @param facing          主朝向
 * @param owner           主人名
 * @param formed          多方块是否成型
 * @param structureErrors 未成型的原因
 * @param slots           槽位结构
 * @param contents        槽位内容
 * @param energy          能量
 * @param config          机器配置
 * @param state           运行状态
 * @param hatches         多方块的仓
 * @param summary         容器统计
 */
public record BlockSnapshot(Target target, BlockInfo block, Coverage coverage, String tier, String facing, String owner,
    Boolean formed, List<String> structureErrors, Slots slots, Map<String, Content> contents, Energy energy,
    Config config, State state, List<Hatch> hatches, Summary summary) {

    /** 探测目标：寻址用 id，认人用名字。 */
    public record Target(String id, String name, String nameKey, int dim, int x, int y, int z) {}

    /** 方块本身。 */
    public record BlockInfo(String id, int meta, String teClass) {}

    /** 槽位结构：机器按角色分组，容器只给总数与上限。 */
    public record Slots(List<SlotGroup> groups, Integer total, Integer limit) {}

    /**
     * 一组同角色的槽位。
     *
     * @param role     角色名，如 input、output、fluidIn、fluidOut
     * @param ids      槽号：物品给数字字符串，流体给 t 加罐下标
     * @param limit    物品每格上限
     * @param capacity 流体槽容量
     */
    public record SlotGroup(String role, List<String> ids, Integer limit, Integer capacity) {}

    /**
     * 一个槽里的内容：要么是物品，要么是流体，其余字段为 null。
     *
     * @param itemId    物品注册名
     * @param itemName  物品显示名
     * @param count     物品数量
     * @param fluidId   流体 id
     * @param fluidName 流体显示名
     * @param amount    流体量
     * @param nbt       NBT token；没有 NBT 时为 null，探针投影不输出这个字段
     */
    public record Content(String itemId, String itemName, Integer count, String fluidId, String fluidName,
        Integer amount, String nbt) {

        /** 物品内容。 */
        public static Content item(String id, String name, int count) {
            return new Content(id, name, count, null, null, null, null);
        }

        /** 物品内容，带 NBT token。 */
        public static Content item(String id, String name, int count, String nbt) {
            return new Content(id, name, count, null, null, null, nbt);
        }

        /** 流体内容。 */
        public static Content fluid(String id, String name, int amount) {
            return new Content(null, null, null, id, name, amount, null);
        }
    }

    /** 能量。 */
    public record Energy(Integer stored, Integer capacity, Integer eut, Integer amperage) {}

    /** 机器配置，不是内容物。 */
    public record Config(Integer circuit, String mode, Boolean batchMode, String voiding, Boolean inputSeparation,
        Boolean lockRecipe) {}

    /** 运行状态。 */
    public record State(String phase, int progressNow, int progressTotal, List<Content> recipeIn,
        List<Content> recipeOut, Integer parallel, String check, String shutdown, Integer efficiency, Integer pollution,
        List<String> maintenance) {}

    /**
     * 多方块身上的一个仓。
     *
     * <p>
     * {@code id} 由坐标派生（见 {@code identity.HatchIds}），是用来指代这个仓的稳定名字；序号只表示
     * 它在本次遍历里的位置，会随结构重检变化，不要拿它当地址。
     *
     * @param id       稳定 id，形如 h-8f3a
     * @param x        方块坐标
     * @param y        方块坐标
     * @param z        方块坐标
     * @param kind     种类
     * @param name     显示名
     * @param slots    槽位结构
     * @param contents 内容
     * @param voltage  电压等级
     * @param missing  缺的工具
     * @param autoPull ME 仓是否自动拉料
     */
    public record Hatch(String id, int x, int y, int z, String kind, String name, Slots slots,
        Map<String, Content> contents, String voltage, List<String> missing, Boolean autoPull) {}

    /** 容器统计。 */
    public record Summary(int kinds, int total) {}
}

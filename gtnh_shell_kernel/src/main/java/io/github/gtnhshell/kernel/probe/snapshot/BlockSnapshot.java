package io.github.gtnhshell.kernel.probe.snapshot;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import io.github.gtnhshell.kernel.identity.BlockIdentity;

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
 * @param hatchCoverage   共用仓扫描的覆盖统计
 */
public record BlockSnapshot(Target target, BlockInfo block, Coverage coverage, String tier, String facing, String owner,
    Boolean formed, List<String> structureErrors, Slots slots, Map<String, Content> contents, Energy energy,
    Config config, State state, List<Hatch> hatches, Summary summary, HatchCoverage hatchCoverage) {

    /**
     * 探测目标：寻址用 id，认人用名字与机器身份。
     *
     * @param id       绑定 id，按坐标探测时可为 null
     * @param name     现算显示名
     * @param dim      维度 id
     * @param x        方块坐标
     * @param y        方块坐标
     * @param z        方块坐标
     * @param machine  是否为 GT 加工机器；机器不再靠旧翻译键重翻名字
     * @param identity 目标方块的当前身份，可为 null
     */
    public record Target(String id, String name, int dim, int x, int y, int z, boolean machine,
        BlockIdentity identity) {}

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
     * @param id         稳定 id，形如 h-8f3a
     * @param x          方块坐标
     * @param y          方块坐标
     * @param z          方块坐标
     * @param kind       种类
     * @param name       显示名
     * @param color      规范颜色名，读不到时为 unknown
     * @param colorId    GT 染料编号，-1 为未染色，读不到时为 null
     * @param sharedWith 同控制台加载范围内与本仓共用该仓的其他机器
     * @param slots      槽位结构
     * @param contents   内容
     * @param voltage    电压等级
     * @param autoPull   ME 仓是否自动拉料
     */
    public record Hatch(String id, int x, int y, int z, String kind, String name, String color, Integer colorId,
        List<SharedMachine> sharedWith, Slots slots, Map<String, Content> contents, String voltage, Boolean autoPull) {

        /** 仓列表与共用名单都不可变，避免投影时被外部改动。 */
        public Hatch {
            sharedWith = sharedWith == null ? List.of() : List.copyOf(sharedWith);
        }
    }

    /**
     * 与本次探测目标共用某个仓的另一台机器。
     *
     * @param id    对方在本控制台里的绑定 id
     * @param name  对方现算的显示名
     * @param hatch 对方的仓键（短哈希，形如 h-xxxx）
     */
    public record SharedMachine(String id, String name, String hatch) {}

    /**
     * 同维度内仓的完整坐标，用于共用仓匹配，不能拿短哈希当地址。
     *
     * @param x 方块坐标
     * @param y 方块坐标
     * @param z 方块坐标
     */
    public record HatchPos(int x, int y, int z) {}

    /**
     * 读目标前已核对的共用仓范围。
     *
     * @param sharedByHatch   仓完整坐标到共用该仓的其他机器名单
     * @param checkedBindings 成功核对的同维度其他绑定数
     * @param incompleteIds   无法核对的绑定 id，按绑定表顺序
     */
    public record HatchSharing(Map<HatchPos, List<SharedMachine>> sharedByHatch, int checkedBindings,
        List<String> incompleteIds) {

        /** 不核对其他机器时的空范围。 */
        public static final HatchSharing NONE = new HatchSharing(Map.of(), 0, List.of());

        /** 共用名单与缺口名单不可变。 */
        public HatchSharing {
            if (sharedByHatch == null) {
                sharedByHatch = Map.of();
            } else {
                Map<HatchPos, List<SharedMachine>> copy = new HashMap<>();
                for (Map.Entry<HatchPos, List<SharedMachine>> entry : sharedByHatch.entrySet()) {
                    List<SharedMachine> entries = entry.getValue();
                    copy.put(entry.getKey(), entries == null ? List.of() : List.copyOf(entries));
                }
                sharedByHatch = Map.copyOf(copy);
            }
            incompleteIds = incompleteIds == null ? List.of() : List.copyOf(incompleteIds);
        }

        /**
         * 按完整坐标取共用该仓的其他机器名单。
         *
         * @param x 方块坐标
         * @param y 方块坐标
         * @param z 方块坐标
         * @return 共用名单；没有时为只读空列表
         */
        public List<SharedMachine> sharedAt(int x, int y, int z) {
            List<SharedMachine> entries = sharedByHatch.get(new HatchPos(x, y, z));
            return entries == null ? List.of() : entries;
        }
    }

    /**
     * 共用仓扫描的覆盖统计。
     *
     * @param hatches         本次报告里的仓总数
     * @param shared          有至少另一台机器共用的仓数
     * @param checkedBindings 成功核对的同维度其他绑定数
     * @param incompleteIds   无法核对的绑定 id，按绑定表顺序
     */
    public record HatchCoverage(int hatches, int shared, int checkedBindings, List<String> incompleteIds) {

        /** 没有多方块仓可统计时的空结果。 */
        public static final HatchCoverage NONE = new HatchCoverage(0, 0, 0, List.of());

        /** 缺口名单不可变。 */
        public HatchCoverage {
            incompleteIds = incompleteIds == null ? List.of() : List.copyOf(incompleteIds);
        }

        /**
         * 由仓列表与核对结果算覆盖统计。
         *
         * @param hatches         本次报告里的仓
         * @param checkedBindings 成功核对的同维度其他绑定数
         * @param incompleteIds   无法核对的绑定 id
         * @return 覆盖统计
         */
        public static HatchCoverage of(List<Hatch> hatches, int checkedBindings, List<String> incompleteIds) {
            List<Hatch> safeHatches = hatches == null ? List.of() : hatches;
            int shared = 0;
            for (Hatch hatch : safeHatches) {
                if (!hatch.sharedWith()
                    .isEmpty()) {
                    shared++;
                }
            }
            return new HatchCoverage(safeHatches.size(), shared, checkedBindings, incompleteIds);
        }
    }

    /** 容器统计。 */
    public record Summary(int kinds, int total) {}
}

package io.github.gtnhshell.kernel.identity;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 配方表到中文机型短名的对照表。
 *
 * <p>
 * 机器的名字按当前配方表来认，不看机器的旧显示名：同一台工业辊压机切到不同模式，配方表变了，
 * 名字里的机型也跟着变。这里只收常用配方表；没有收录的表不能瞎起名字，统一给
 * {@link #UNKNOWN} 并让调用方保留配方表原 ID，方便定位缺口。
 *
 * <p>
 * 纯查表，不碰游戏类，可以脱离游戏直接测。
 */
public final class MachineTypes {

    /** 配方表没有登记短名时的显式占位。 */
    public static final String UNKNOWN = "unknown";

    /** 配方表 unlocalizedName 到机型短名的只读映射。 */
    private static final Map<String, String> NAMES;

    static {
        Map<String, String> names = new LinkedHashMap<>();
        // 弯曲、冲压与化工。
        names.put("gt.recipe.metalbender", "卷板机");
        names.put("gt.recipe.press", "冲压机床");
        names.put("gt.recipe.largechemicalreactor", "化学反应釜");
        names.put("gt.recipe.chemicalreactor", "化学反应釜");
        // 基础加工单方块与同名多方块共用。
        names.put("gt.recipe.alloysmelter", "合金炉");
        names.put("gt.recipe.arcfurnace", "电弧炉");
        names.put("gt.recipe.assembler", "组装机");
        names.put("gt.recipe.autoclave", "高压釜");
        names.put("gt.recipe.brewer", "酿造机");
        names.put("gt.recipe.canner", "装罐机");
        names.put("gt.recipe.centrifuge", "离心机");
        names.put("gt.recipe.chemicalbath", "化学浸洗机");
        names.put("gt.recipe.circuitassembler", "电路组装机");
        names.put("gt.recipe.compressor", "压缩机");
        names.put("gt.recipe.cuttingsaw", "切割机");
        names.put("gt.recipe.distillationtower", "蒸馏塔");
        names.put("gt.recipe.distillery", "蒸馏室");
        names.put("gt.recipe.electrolyzer", "电解机");
        names.put("gt.recipe.electromagneticseparator", "电磁选矿机");
        names.put("gt.recipe.extractor", "提取机");
        names.put("gt.recipe.extruder", "压模机");
        names.put("gt.recipe.fermenter", "发酵机");
        names.put("gt.recipe.fluidextractor", "流体提取机");
        names.put("gt.recipe.fluidheater", "流体加热机");
        names.put("gt.recipe.fluidsolidifier", "流体固化机");
        names.put("gt.recipe.furnace", "电炉");
        names.put("gt.recipe.hammer", "锻造锤");
        names.put("gt.recipe.laserengraver", "激光蚀刻机");
        names.put("gt.recipe.lathe", "车床");
        names.put("gt.recipe.macerator", "粉碎机");
        names.put("gt.recipe.microwave", "微波炉");
        names.put("gt.recipe.mixer", "搅拌机");
        names.put("gt.recipe.orewasher", "洗矿机");
        names.put("gt.recipe.packager", "打包机");
        names.put("gt.recipe.polarizer", "极化器");
        names.put("gt.recipe.printer", "打印机");
        names.put("gt.recipe.replicator", "复制机");
        names.put("gt.recipe.scanner", "扫描仪");
        names.put("gt.recipe.sifter", "筛选机");
        names.put("gt.recipe.simplewasher", "简易洗矿机");
        names.put("gt.recipe.thermalcentrifuge", "热力离心机");
        names.put("gt.recipe.unpackager", "拆包机");
        names.put("gt.recipe.wiremill", "线材轧机");
        // 常见多方块加工表。
        names.put("gt.recipe.alloyblastsmelter", "合金熔炼炉");
        names.put("gt.recipe.blastfurnace", "高炉");
        names.put("gt.recipe.cokeoven", "焦炉");
        names.put("gt.recipe.multicentrifuge", "离心机");
        names.put("gt.recipe.multielectro", "电解机");
        names.put("gt.recipe.multimixer", "搅拌机");
        names.put("gt.recipe.multidehydrator", "脱水机");
        names.put("gt.recipe.chemicaldehydrator", "脱水机");
        names.put("gt.recipe.craker", "裂化机");
        names.put("gt.recipe.fusionreactor", "聚变反应堆");
        names.put("gt.recipe.implosioncompressor", "聚爆压缩机");
        names.put("gt.recipe.industrialcokeoven", "工业焦炉");
        names.put("gt.recipe.large_hadron_collider", "大型强子对撞机");
        names.put("gt.recipe.moleculartransformer", "分子重组仪");
        names.put("gt.recipe.multiblockrockbreaker", "造石机");
        names.put("gt.recipe.neutroniumcompressor", "中子素压缩机");
        names.put("gt.recipe.plasmaforge", "等离子熔炉");
        names.put("gt.recipe.primitiveblastfurnace", "土高炉");
        names.put("gt.recipe.pyro", "热解炉");
        names.put("gt.recipe.rockbreaker", "造石机");
        names.put("gt.recipe.vacuumfreezer", "真空冷冻机");
        names.put("gt.recipe.vacfurnace", "真空炉");
        NAMES = Collections.unmodifiableMap(names);
    }

    private MachineTypes() {}

    /**
     * 按配方表取中文机型短名。
     *
     * @param recipeMapId 配方表 unlocalizedName，可为 null
     * @return 收录的短名；未收录或为空时为 {@link #UNKNOWN}
     */
    public static String of(String recipeMapId) {
        if (recipeMapId == null || recipeMapId.isEmpty()) {
            return UNKNOWN;
        }
        String name = NAMES.get(recipeMapId);
        return name == null ? UNKNOWN : name;
    }
}

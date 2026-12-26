package io.github.gtnhshell.kernel.identity;

import java.util.List;

/**
 * 一个方块的身份：它是什么、叫什么、当前用什么配方表、能吃到什么电压档。
 *
 * <p>
 * 只装不可变的值，不装方块实体本身。名字与档位都由这里现算而不是存档，所以机器改名、升级、
 * 换能源仓或切换模式之后，下一次读出来的身份自然就是新的。
 *
 * @param blockId          方块注册名，如 gregtech:gt.blockmachines
 * @param meta             方块元数据
 * @param teClass          方块实体类名
 * @param nameKey          原始显示名的翻译键，保留给探针的旧字段，不再用来重翻新名字
 * @param displayName      GT 原始本地化显示名
 * @param tier             有效配方供电档位名，如 HV、EV；不供电时为 none，读不到时为 unknown
 * @param machineType      按当前配方表取的中文机型短名；未收录为 unknown；非加工方块回退显示名
 * @param multiblock       是否为多方块控制器
 * @param mode             当前模式号字符串；没有模式切换时为 null
 * @param recipeMap        当前配方表 unlocalizedName，读不到时为 null
 * @param energyHatchTiers 原始能源输入仓档位名列表，每个有效仓一项；单方块为空
 */
public record BlockIdentity(String blockId, int meta, String teClass, String nameKey, String displayName, String tier,
    String machineType, boolean multiblock, String mode, String recipeMap, List<String> energyHatchTiers) {

    /** 固化仓级列表，防止读侧被外部修改。 */
    public BlockIdentity {
        energyHatchTiers = energyHatchTiers == null ? List.of() : List.copyOf(energyHatchTiers);
    }

    /**
     * 兼容旧测试与纯名字调用的简化构造：没有配方表信息的方块把显示名当作机型短名。
     *
     * <p>
     * 只给不关心配方表、模式与仓级的调用方用；游戏内身份一律走
     * {@link IdentityReader#of(net.minecraft.tileentity.TileEntity)} 的完整构造。
     *
     * @param blockId     方块注册名
     * @param meta        方块元数据
     * @param teClass     方块实体类名
     * @param nameKey     原始翻译键
     * @param displayName 原始显示名
     * @param tier        档位名
     */
    public BlockIdentity(String blockId, int meta, String teClass, String nameKey, String displayName, String tier) {
        this(
            blockId,
            meta,
            teClass,
            nameKey,
            displayName,
            tier,
            displayName == null || displayName.isEmpty() ? MachineTypes.UNKNOWN : displayName,
            false,
            null,
            null,
            List.of());
    }
}

package io.github.gtnhshell.kernel.identity;

/**
 * 一个方块的身份：它是什么、叫什么、什么电压等级。
 *
 * <p>
 * 只装不可变的值，不装方块实体本身。名字由这里推导而不是存档，所以机器改名、升级、
 * 换能源仓之后，下一次读出来的身份自然就是新的。
 *
 * @param blockId     方块注册名，如 gregtech:gt.blockmachines
 * @param meta        方块元数据
 * @param teClass     方块实体类名
 * @param nameKey     显示名的翻译键，客户端可据此翻成自己的语言
 * @param displayName 按当前服务端语言渲染出来的显示名
 * @param tier        电压等级名，如 LV；不是 GT 机器时为 none
 */
public record BlockIdentity(String blockId, int meta, String teClass, String nameKey, String displayName,
    String tier) {}

package io.github.gtnhshell.kernel.console;

import java.util.UUID;

/**
 * 一条绑定：控制台内唯一的 id 指向一个坐标。
 *
 * <p>
 * 存的是 id 与坐标，不存名字。名字由目标方块当前的身份现算——机器升级、改名、拆走，
 * 名字自己会跟着变，不会留下一条与事实不符的记录。
 *
 * <p>
 * id 只在绑定创建时生成一次，之后不随任何东西改变，是寻址的唯一依据；名字只是给人看的标签。
 *
 * @param id  绑定 id，控制台内唯一、终身不变
 * @param dim 维度 id
 * @param x   方块坐标
 * @param y   方块坐标
 * @param z   方块坐标
 */
public record Binding(String id, int dim, int x, int y, int z) {

    /**
     * 生成一个新的绑定 id。
     *
     * @return 形如 b-1a2b3c4d 的短 id
     */
    public static String newId() {
        return "b-" + UUID.randomUUID()
            .toString()
            .substring(0, 8);
    }
}

package io.github.gtnhshell.kernel.console;

/**
 * 一条绑定：控制台内唯一的名字指向一个坐标。
 *
 * <p>
 * 名字是给人或 AI 引用的短称，坐标是真实位置。名字由目标方块自己的名字推导，玩家不需要输入。
 *
 * @param name 名字，在所属控制台内唯一
 * @param dim  维度 id
 * @param x    方块坐标
 * @param y    方块坐标
 * @param z    方块坐标
 */
public record Binding(String name, int dim, int x, int y, int z) {}

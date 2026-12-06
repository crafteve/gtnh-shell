package io.github.gtnhshell.kernel.console;

import net.minecraft.nbt.NBTTagCompound;

/**
 * 一条绑定：名字指向某台机器或容器。
 *
 * @param name 名字，在所属控制台内唯一
 * @param dim  维度 id
 * @param x    坐标
 * @param y    坐标
 * @param z    坐标
 */
public record Binding(String name, int dim, int x, int y, int z) {

    /**
     * 写进 NBT。
     *
     * @param tag 目标
     */
    public void writeTo(NBTTagCompound tag) {
        tag.setString("name", name);
        tag.setInteger("dim", dim);
        tag.setInteger("x", x);
        tag.setInteger("y", y);
        tag.setInteger("z", z);
    }

    /**
     * 从 NBT 读。
     *
     * @param tag 来源
     * @return 绑定
     */
    public static Binding readFrom(NBTTagCompound tag) {
        return new Binding(
            tag.getString("name"),
            tag.getInteger("dim"),
            tag.getInteger("x"),
            tag.getInteger("y"),
            tag.getInteger("z"));
    }
}

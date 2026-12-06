package io.github.gtnhshell.kernel.console;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

/**
 * 绑定表的存档读写。
 *
 * <p>
 * 键名只在这里出现一次，读写成对。写进去的是名字加坐标五个字段，
 * 与原版箱子把物品列表写进方块实体同一个路子。
 *
 * <p>
 * 读的时候容错：名字为空、坐标重复的单条直接跳过，不能让一处坏数据废掉整张表；
 * 数据里根本没有这个键时保持原样，绝不清空内存里已有的表。
 */
public final class BindingNbt {

    /** 绑定列表的键名。 */
    public static final String KEY_BINDINGS = "bindings";

    /** 名字。 */
    public static final String KEY_NAME = "name";

    /** 维度。 */
    public static final String KEY_DIM = "dim";

    /** 坐标 x。 */
    public static final String KEY_X = "x";

    /** 坐标 y。 */
    public static final String KEY_Y = "y";

    /** 坐标 z。 */
    public static final String KEY_Z = "z";

    private BindingNbt() {}

    /**
     * 把整张表写进 NBT。
     *
     * @param table 绑定表
     * @param tag   目标
     */
    public static void write(BindingTable table, NBTTagCompound tag) {
        NBTTagList list = new NBTTagList();
        for (Binding binding : table.all()) {
            NBTTagCompound entry = new NBTTagCompound();
            entry.setString(KEY_NAME, binding.name());
            entry.setInteger(KEY_DIM, binding.dim());
            entry.setInteger(KEY_X, binding.x());
            entry.setInteger(KEY_Y, binding.y());
            entry.setInteger(KEY_Z, binding.z());
            list.appendTag(entry);
        }
        tag.setTag(KEY_BINDINGS, list);
    }

    /**
     * 从 NBT 读回整张表。
     *
     * <p>
     * 键缺失时直接返回：一份不带绑定表的数据不该把内存里的表清空。
     *
     * @param table 绑定表
     * @param tag   来源
     */
    public static void read(BindingTable table, NBTTagCompound tag) {
        if (!tag.hasKey(KEY_BINDINGS, 9)) {
            return;
        }
        table.clear();
        NBTTagList list = tag.getTagList(KEY_BINDINGS, 10);
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound entry = list.getCompoundTagAt(i);
            table.add(
                new Binding(
                    entry.getString(KEY_NAME),
                    entry.getInteger(KEY_DIM),
                    entry.getInteger(KEY_X),
                    entry.getInteger(KEY_Y),
                    entry.getInteger(KEY_Z)));
        }
    }
}

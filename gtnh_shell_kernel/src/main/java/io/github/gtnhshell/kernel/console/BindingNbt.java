package io.github.gtnhshell.kernel.console;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

/**
 * 绑定表的存档读写。
 *
 * <p>
 * 键名只在这里出现一次，读写成对。写进去的是 id 加坐标五个字段——名字不存，它由方块当前
 * 的身份现算。
 *
 * <p>
 * 兼容旧档：老版本存的是名字加坐标，没有 id。读到这种条目时生成一个新 id 并保留坐标，
 * 名字直接丢弃——名字本来就能重算，丢了不会少任何信息。
 *
 * <p>
 * 读的时候容错：坐标重复的单条直接跳过，不能让一处坏数据废掉整张表；
 * 数据里根本没有这个键时保持原样，绝不清空内存里已有的表。
 */
public final class BindingNbt {

    /** 绑定列表的键名。 */
    public static final String KEY_BINDINGS = "bindings";

    /** 绑定 id。 */
    public static final String KEY_ID = "id";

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
            entry.setString(KEY_ID, binding.id());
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
            String id = entry.getString(KEY_ID);
            if (id == null || id.isEmpty()) {
                // 旧档只存名字，补一个 id 就够；坐标才是绑定的本体。
                id = Binding.newId();
            }
            table.add(
                new Binding(
                    id,
                    entry.getInteger(KEY_DIM),
                    entry.getInteger(KEY_X),
                    entry.getInteger(KEY_Y),
                    entry.getInteger(KEY_Z)));
        }
    }
}

package io.github.gtnhshell.kernel.identity;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagByte;
import net.minecraft.nbt.NBTTagByteArray;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagDouble;
import net.minecraft.nbt.NBTTagFloat;
import net.minecraft.nbt.NBTTagInt;
import net.minecraft.nbt.NBTTagIntArray;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagLong;
import net.minecraft.nbt.NBTTagShort;
import net.minecraft.nbt.NBTTagString;

/**
 * 把物品的 NBT 压成一个短 token，供 AI 在搬运时匹配「同一个东西」。
 *
 * <p>
 * 不能直接哈希 NBT：1.7.10 的 NBTTagCompound 内部是 HashMap，toString 的键顺序每次可能不同，
 * 同一物品两次会得到两个 token。所以先把结构规范化成一段确定性文本——Compound 按字典序排键，
 * List 保持原顺序（列表本身有序），每个值都带类型标记与长度前缀，避免拼接歧义——再取 SHA-1
 * 的前 8 位。
 *
 * <p>
 * 空 NBT 返回 null：没有 NBT 的物品不需要 token，调用方据此决定「不区分」。
 *
 * <p>
 * 局限（写进规格）：只保证同一次读取内相同 NBT 得到相同 token。NBT 自身会变的东西
 * （时间戳、随机种子、UUID）每次都会变，无法匹配。
 */
public final class NbtTokens {

    /** token 长度：8 位小写十六进制，32 位，本规模下碰撞可忽略。 */
    private static final int TOKEN_LENGTH = 8;

    private NbtTokens() {}

    /**
     * 算一个 NBT 的 token。
     *
     * @param tag NBT，可为 null
     * @return 8 位小写 token；NBT 为空时返回 null
     */
    public static String of(NBTTagCompound tag) {
        if (tag == null || tag.hasNoTags()) {
            return null;
        }
        StringBuilder normalized = new StringBuilder(128);
        write(tag, normalized);
        return hash(normalized.toString());
    }

    /** 递归写规范化文本。 */
    private static void write(NBTBase base, StringBuilder out) {
        if (base == null) {
            out.append("n;");
            return;
        }
        out.append(base.getId())
            .append('#');
        switch (base.getId()) {
            case 1:
                out.append(((NBTTagByte) base).func_150290_f());
                break;
            case 2:
                out.append(((NBTTagShort) base).func_150289_e());
                break;
            case 3:
                out.append(((NBTTagInt) base).func_150287_d());
                break;
            case 4:
                out.append(((NBTTagLong) base).func_150291_c());
                break;
            case 5:
                out.append(((NBTTagFloat) base).func_150288_h());
                break;
            case 6:
                out.append(((NBTTagDouble) base).func_150286_g());
                break;
            case 7:
                for (byte value : ((NBTTagByteArray) base).func_150292_c()) {
                    out.append(value)
                        .append(',');
                }
                break;
            case 8:
                writeString(((NBTTagString) base).func_150285_a_(), out);
                break;
            case 9:
                writeList((NBTTagList) base, out);
                break;
            case 10:
                writeCompound((NBTTagCompound) base, out);
                break;
            case 11:
                for (int value : ((NBTTagIntArray) base).func_150302_c()) {
                    out.append(value)
                        .append(',');
                }
                break;
            default:
                break;
        }
        out.append(';');
    }

    /**
     * 列表：元素是 Compound 时递归；其余原始类型直接用列表自己的文本。
     *
     * <p>
     * 1.7.10 的 NBTTagList 没有通用取元素的公开方法，只对 Compound 与少数类型开了口子。
     * 原始类型元素的 toString 是确定的（如 1b、2s），列表本身有序，所以整段文本可以直接用，
     * 不会引入顺序问题。
     */
    private static void writeList(NBTTagList list, StringBuilder out) {
        if (list.func_150303_d() == 10) {
            int size = list.tagCount();
            out.append(size)
                .append('[');
            for (int index = 0; index < size; index++) {
                write(list.getCompoundTagAt(index), out);
            }
            out.append(']');
            return;
        }
        out.append(list.toString());
    }

    /** Compound 的键必须排序后写，否则顺序不稳。 */
    private static void writeCompound(NBTTagCompound tag, StringBuilder out) {
        List<String> keys = new ArrayList<>(tag.func_150296_c());
        Collections.sort(keys);
        out.append(keys.size())
            .append('{');
        for (String key : keys) {
            writeString(key, out);
            out.append('=');
            write(tag.getTag(key), out);
        }
        out.append('}');
    }

    /** 字符串带长度前缀，避免 "a=b" 与 "a"+"=b" 拼接撞车。 */
    private static void writeString(String value, StringBuilder out) {
        if (value == null) {
            out.append("-1:");
            return;
        }
        out.append(value.length())
            .append(':')
            .append(value);
    }

    /** SHA-1 前 8 位小写十六进制。 */
    private static String hash(String text) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-1");
            byte[] bytes = digest.digest(text.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(TOKEN_LENGTH);
            for (int index = 0; index < TOKEN_LENGTH / 2; index++) {
                hex.append(Character.forDigit((bytes[index] >> 4) & 0xF, 16));
                hex.append(Character.forDigit(bytes[index] & 0xF, 16));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException e) {
            return null;
        }
    }
}

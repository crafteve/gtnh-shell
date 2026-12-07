package io.github.gtnhshell.kernel.quantity;

import java.util.Locale;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

/**
 * 把数量写成 JSON：小数字保持数字，大数字收成带单位的短文本。
 *
 * <p>
 * 动因是 ME 网络里的存量动辄十几位（4.5e15），原样写出来纯属浪费 token，也没有意义——搬运的上限
 * 本来就是 int。规则写死：
 * <ul>
 * <li>绝对值小于 {@link #THRESHOLD} 时原样给整数，保证精确。</li>
 * <li>否则给三位有效数字加单位：k、M、G、T、P、E。</li>
 * </ul>
 *
 * <p>
 * 纯函数，不引用游戏类，可直接单测。
 */
public final class Quantity {

    /** 开始压缩的阈值：一万以下原样输出，避免把 1300 写成 1.30k 反而更长。 */
    public static final long THRESHOLD = 10000L;

    /** 单位，从千开始。 */
    private static final String[] UNITS = { "k", "M", "G", "T", "P", "E" };

    private Quantity() {}

    /**
     * 数字是否会被压缩成文本。
     *
     * @param value 数量
     * @return 会压缩为 true
     */
    public static boolean isCompact(long value) {
        return Math.abs(value) >= THRESHOLD;
    }

    /**
     * 数量的文本形式。
     *
     * @param value 数量
     * @return 小于阈值时是纯整数，否则是带单位的三位有效数字
     */
    public static String text(long value) {
        if (!isCompact(value)) {
            return Long.toString(value);
        }
        boolean negative = value < 0;
        double scaled = Math.abs((double) value);
        int unit = -1;
        while (scaled >= 1000D && unit < UNITS.length - 1) {
            scaled /= 1000D;
            unit++;
        }
        // 999999 会先落到 999.999k，四舍五入成 1000k；这种要再抬一级写成 1.00M。
        if (scaled >= 999.5D && unit < UNITS.length - 1) {
            scaled /= 1000D;
            unit++;
        }
        String suffix = unit < 0 ? "" : UNITS[unit];
        String number = scaled >= 100D ? String.format(Locale.ROOT, "%.0f", scaled)
            : scaled >= 10D ? String.format(Locale.ROOT, "%.1f", scaled) : String.format(Locale.ROOT, "%.2f", scaled);
        return (negative ? "-" : "") + number + suffix;
    }

    /**
     * 投影成 JSON 值。
     *
     * @param value 数量
     * @return 小数字是数字，大数字是字符串
     */
    public static JsonElement json(long value) {
        return isCompact(value) ? new JsonPrimitive(text(value)) : new JsonPrimitive(value);
    }
}

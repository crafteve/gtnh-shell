package io.github.gtnhshell.kernel.identity;

/**
 * 多方块仓的稳定 id：由仓的方块坐标派生，形如 {@code h-8f3a}。
 *
 * <p>
 * 不用“第几个仓”，是因为序号会随结构重检重排，同一个仓可能从 3 变成 5。也不用 UUID——仓是 GT
 * 的方块，挂不了自己的存档数据；而坐标本来就唯一且稳定，只要那个方块不动，指代就不变。
 *
 * <p>
 * 纯函数，可在 JUnit 里直接测。
 */
public final class HatchIds {

    /** 前四位的十六进制。 */
    private static final int MASK = 0xFFFF;

    private HatchIds() {}

    /**
     * 由坐标算仓 id。
     *
     * @param x 方块坐标
     * @param y 方块坐标
     * @param z 方块坐标
     * @return 形如 h-8f3a 的 id
     */
    public static String of(int x, int y, int z) {
        long hash = (x * 0x9E3779B1L) ^ (y * 0x85EBCA77L) ^ (z * 0xC2B2AE3DL);
        int bits = (int) ((hash >>> 16) ^ hash) & MASK;
        return "h-" + String.format(java.util.Locale.ROOT, "%04x", bits);
    }
}

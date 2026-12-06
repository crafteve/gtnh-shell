package io.github.gtnhshell.kernel.execution;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import io.github.gtnhshell.kernel.KernelMod;

/**
 * 全局结果表：按请求号存放所有终态结果，等 {@code job_status} 来取。
 *
 * <p>
 * 只有主线程会碰它：任务完成时在 tick 里写，查询时在收包处理里读，两者都在主线程，
 * 所以不需要任何同步手段。
 *
 * <p>
 * 放在服务器全局而不是控制台里，是因为区块卸载是临时的：玩家走远一趟回来，
 * 「已经做完的事」不该跟着消失。控制台真被拆了，结果也留到自然过期。
 */
public final class ResultTable {

    /** 总条数上限。 */
    public static final int MAX_ENTRIES = 512;

    /** 单个控制台的结果条数上限。 */
    public static final int MAX_PER_CONSOLE = 128;

    /** 总量上限，按估算字节算。 */
    public static final long MAX_BYTES = 16L * 1024L * 1024L;

    /** 保留时长：统一三十分钟。 */
    public static final long TTL_MILLIS = 30L * 60L * 1000L;

    /** 插入顺序即淘汰顺序。 */
    private static final Map<String, ResultEntry> ENTRIES = new LinkedHashMap<>();

    /** 当前估算总字节。 */
    private static long totalBytes;

    private ResultTable() {}

    /**
     * 写入一条结果；到限额时先淘汰最旧的并留痕。
     *
     * @param entry 记录
     */
    public static void put(ResultEntry entry) {
        if (entry == null || entry.requestId() == null) {
            return;
        }
        ResultEntry previous = ENTRIES.remove(entry.requestId());
        if (previous != null) {
            totalBytes -= previous.bytes();
        }
        while (needsEviction(entry)) {
            if (!evictOldest()) {
                break;
            }
        }
        ENTRIES.put(entry.requestId(), entry);
        totalBytes += entry.bytes();
    }

    /**
     * 按请求号查一条结果，顺带清理过期项。
     *
     * @param requestId 请求号
     * @return 记录；没有或已过期时为 null
     */
    public static ResultEntry get(String requestId) {
        sweep();
        return requestId == null ? null : ENTRIES.get(requestId);
    }

    /**
     * 列出某个控制台的结果，最新在前。
     *
     * @param consoleId 控制台令牌
     * @return 记录列表
     */
    public static List<ResultEntry> byConsole(String consoleId) {
        sweep();
        List<ResultEntry> result = new ArrayList<>();
        for (ResultEntry entry : ENTRIES.values()) {
            if (entry.consoleId()
                .equals(consoleId)) {
                result.add(entry);
            }
        }
        return result;
    }

    /** 清掉已过期的记录。 */
    public static void sweep() {
        long now = System.currentTimeMillis();
        Iterator<Map.Entry<String, ResultEntry>> iterator = ENTRIES.entrySet()
            .iterator();
        while (iterator.hasNext()) {
            ResultEntry entry = iterator.next()
                .getValue();
            if (entry.expiresAt() <= now) {
                totalBytes -= entry.bytes();
                iterator.remove();
            }
        }
    }

    /**
     * 当前条数，供日志与测试用。
     *
     * @return 条数
     */
    public static int size() {
        return ENTRIES.size();
    }

    /** 判断是否要先腾地方。 */
    private static boolean needsEviction(ResultEntry incoming) {
        if (ENTRIES.size() >= MAX_ENTRIES || totalBytes + incoming.bytes() > MAX_BYTES) {
            return true;
        }
        int sameConsole = 0;
        for (ResultEntry entry : ENTRIES.values()) {
            if (entry.consoleId()
                .equals(incoming.consoleId())) {
                sameConsole++;
            }
        }
        return sameConsole >= MAX_PER_CONSOLE;
    }

    /** 淘汰最旧的一条并留痕。 */
    private static boolean evictOldest() {
        Iterator<Map.Entry<String, ResultEntry>> iterator = ENTRIES.entrySet()
            .iterator();
        if (!iterator.hasNext()) {
            return false;
        }
        ResultEntry oldest = iterator.next()
            .getValue();
        iterator.remove();
        totalBytes -= oldest.bytes();
        KernelMod.LOG.warn("结果表到达上限，淘汰最旧一条：id={} console={}", oldest.requestId(), oldest.consoleId());
        return true;
    }
}

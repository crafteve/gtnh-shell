package io.github.gtnhshell.kernel.execution;

/**
 * 结果表里的一条记录。
 *
 * @param requestId 请求号，同时是工单号与查表键
 * @param consoleId 发起时所属的控制台令牌，用于核对归属
 * @param payload   终态结果 JSON
 * @param expiresAt 过期时刻，毫秒时间戳
 * @param bytes     估算字节数，用于总量控制
 */
public record ResultEntry(String requestId, String consoleId, String payload, long expiresAt, int bytes) {

    /**
     * 造一条记录并带上过期时间。
     *
     * @param requestId 请求号
     * @param consoleId 控制台令牌
     * @param payload   终态结果 JSON
     * @return 记录
     */
    public static ResultEntry of(String requestId, String consoleId, String payload) {
        String text = payload == null ? "" : payload;
        return new ResultEntry(
            requestId,
            consoleId,
            text,
            System.currentTimeMillis() + ResultTable.TTL_MILLIS,
            text.length() * 2);
    }
}

package io.github.gtnhshell.kernel.bridge;

import java.util.concurrent.CompletableFuture;

/**
 * 一次桥请求：操作名、参数、截止时刻与结果交接槽。
 *
 * <p>
 * 用 {@link CompletableFuture} 而不是 wait/notify，避免「服务端先完成、等方后进入等待」导致的丢唤醒。
 *
 * @param op            操作名，probe 或 bindings
 * @param consoleId     控制台身份令牌，bindings 操作必填
 * @param dim           维度 id，probe 用
 * @param x             方块坐标，probe 用
 * @param y             方块坐标，probe 用
 * @param z             方块坐标，probe 用
 * @param deadlineNanos 截止时刻
 * @param future        结果交接槽
 */
public record BridgeRequest(String op, String consoleId, int dim, int x, int y, int z, long deadlineNanos,
    CompletableFuture<String> future) {}

package io.github.gtnhshell.kernel.execution;

/**
 * 队列里的一项：谁发的、属于哪个控制台、要做什么。
 *
 * @param requestId  请求号，同时也是工单号
 * @param consoleId  所属控制台的令牌
 * @param playerName 发起玩家的名字，回包与失败通知都按它找人
 * @param operator   具体工作
 */
public record QueueEntry(String requestId, String consoleId, String playerName, Operator operator) {}

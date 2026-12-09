package io.github.gtnhshell.kernel.execution;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import io.github.gtnhshell.kernel.KernelMod;

/**
 * 一个控制台的队列：先进先出，用游标轮转推进，避免队头吃满预算让队尾永远轮不上。
 *
 * <p>
 * 只有主线程会碰这个队列，所以内部只用普通集合，不加任何同步。
 */
public final class ConsoleQueue {

    /** 单个控制台允许积压的工单数。 */
    public static final int MAX_ENTRIES = 16;

    /** 所属控制台令牌。 */
    private final String consoleId;

    /** 待推进的项，按加入顺序。 */
    private final List<QueueEntry> entries = new ArrayList<>();

    /** 本 tick 从哪一项开始看。 */
    private int cursor;

    /**
     * 构造一个队列。
     *
     * @param consoleId 控制台令牌
     */
    public ConsoleQueue(String consoleId) {
        this.consoleId = consoleId;
    }

    /**
     * 所属控制台令牌。
     *
     * @return 令牌
     */
    public String consoleId() {
        return consoleId;
    }

    /**
     * 是否已满。
     *
     * @return 满了为 true
     */
    public boolean isFull() {
        return entries.size() >= MAX_ENTRIES;
    }

    /**
     * 是否已经没有待办。
     *
     * @return 空为 true
     */
    public boolean isEmpty() {
        return entries.isEmpty();
    }

    /**
     * 当前积压条数。
     *
     * @return 条数
     */
    public int size() {
        return entries.size();
    }

    /**
     * 只读的待办列表，供查询用。
     *
     * @return 只读列表
     */
    public List<QueueEntry> entries() {
        return Collections.unmodifiableList(entries);
    }

    /**
     * 加入一项；满了拒绝。
     *
     * @param entry 待办
     * @return 加入成功为 true
     */
    public boolean add(QueueEntry entry) {
        if (isFull() || entry == null) {
            return false;
        }
        entries.add(entry);
        return true;
    }

    /**
     * 按请求号取出一项，用于取消。
     *
     * @param requestId 请求号
     * @return 取出的项；没有时为 null
     */
    public QueueEntry remove(String requestId) {
        for (int i = 0; i < entries.size(); i++) {
            if (entries.get(i)
                .requestId()
                .equals(requestId)) {
                QueueEntry removed = entries.remove(i);
                if (cursor > i) {
                    cursor--;
                }
                return removed;
            }
        }
        return null;
    }

    /**
     * 推进一段时间：从游标处轮转，做完的出队并交给收尾回调。
     *
     * <p>
     * 返回 {@link Operator.Outcome#WAITING} 的项记进本 tick 的已等集合，随后跳过它，
     * 保证一项每 tick 最多推进一次；全部待办都在等时立刻收手，不拿 guard 空转。
     * 集合只活一次 drain，也就是一个 tick，所以不需要任何清理。
     *
     * @param deadlineNanos 本队列本次的截止时刻
     * @param sink          收尾去向
     */
    public void drain(long deadlineNanos, CompletionSink sink) {
        Set<String> parked = new HashSet<>();
        int guard = entries.size() * 2 + 8;
        while (guard-- > 0 && !entries.isEmpty() && System.nanoTime() < deadlineNanos) {
            if (allParked(entries, parked)) {
                break;
            }
            if (cursor >= entries.size()) {
                cursor = 0;
            }
            QueueEntry entry = entries.get(cursor);
            if (isParked(entry, parked)) {
                cursor++;
                continue;
            }
            Operator.Outcome outcome;
            try {
                outcome = entry.operator()
                    .step();
            } catch (Throwable error) {
                KernelMod.LOG.error("操作器执行异常：id=" + entry.requestId(), error);
                entries.remove(cursor);
                sink.completed(entry, ResultJson.failure("internal_error"));
                continue;
            }
            if (outcome == Operator.Outcome.DONE) {
                entries.remove(cursor);
                sink.completed(
                    entry,
                    entry.operator()
                        .payloadJson());
            } else if (outcome == Operator.Outcome.FAILED) {
                entries.remove(cursor);
                sink.completed(
                    entry,
                    ResultJson.failure(
                        entry.operator()
                            .failureCode(),
                        entry.operator()
                            .payloadJson()));
            } else if (outcome == Operator.Outcome.WAITING) {
                parked.add(entry.requestId());
                cursor++;
            } else {
                cursor++;
            }
        }
        if (cursor >= entries.size()) {
            cursor = 0;
        }
    }

    /**
     * 这一项本 tick 是否已经停在等外部条件。
     *
     * @param entry  待办
     * @param parked 本 tick 已等的请求号
     * @return 已等为 true
     */
    static boolean isParked(QueueEntry entry, Set<String> parked) {
        return entry != null && parked.contains(entry.requestId());
    }

    /**
     * 剩下的待办是否都已停在等外部条件。
     *
     * <p>
     * 必须逐项比对：完成项会从 entries 出队，而 {@code parked} 里仍留着它们的请求号，
     * 拿两边大小比会把「还有没推进的项」误判成「全都在等」。
     *
     * @param entries 待办
     * @param parked  本 tick 已等的请求号
     * @return 全部已等为 true；待办为空也算 true
     */
    static boolean allParked(List<QueueEntry> entries, Set<String> parked) {
        for (QueueEntry entry : entries) {
            if (!isParked(entry, parked)) {
                return false;
            }
        }
        return true;
    }

    /**
     * 整队作废：每一项都以同一个错误码收尾，然后清空。
     *
     * @param code 错误码
     * @param sink 收尾去向
     */
    public void failAll(String code, CompletionSink sink) {
        String payload = ResultJson.failure(code);
        for (QueueEntry entry : entries) {
            sink.completed(entry, payload);
        }
        entries.clear();
        cursor = 0;
    }
}

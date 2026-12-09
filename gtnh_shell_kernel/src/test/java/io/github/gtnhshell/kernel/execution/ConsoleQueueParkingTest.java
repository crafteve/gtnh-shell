package io.github.gtnhshell.kernel.execution;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

/**
 * 队列的等待停放判定：本 tick 已等的项不再推进，完成项出队后不把没推进的项误判成已等。
 */
class ConsoleQueueParkingTest {

    @Test
    void picksOnlyListedRequestIds() {
        Set<String> parked = new HashSet<>();
        parked.add("r-a");
        assertTrue(ConsoleQueue.isParked(entry("r-a"), parked));
        assertFalse(ConsoleQueue.isParked(entry("r-b"), parked));
    }

    @Test
    void notAllParkedWhileOneIsStillRunnable() {
        Set<String> parked = new HashSet<>();
        parked.add("r-a");
        assertFalse(ConsoleQueue.allParked(List.of(entry("r-a"), entry("r-b")), parked));
    }

    @Test
    void allParkedWhenEveryEntryParked() {
        Set<String> parked = new HashSet<>();
        parked.add("r-a");
        parked.add("r-b");
        assertTrue(ConsoleQueue.allParked(List.of(entry("r-a"), entry("r-b")), parked));
    }

    @Test
    void leftoverOfCompletedEntryDoesNotHideRunnableOne() {
        Set<String> parked = new HashSet<>();
        parked.add("r-a");
        // 数量相同但请求号不同：按大小比会误判成「全都在等」，逐项比对必须是否。
        assertFalse(ConsoleQueue.allParked(List.of(entry("r-b")), parked));
    }

    @Test
    void emptyQueueCountsAsAllParked() {
        assertTrue(ConsoleQueue.allParked(List.of(), new HashSet<>()));
    }

    /** 造一项；停放判定只看请求号，操作器给个最小实现即可。 */
    private static QueueEntry entry(String requestId) {
        return new QueueEntry(requestId, "console", "player", new IdleOperator());
    }

    /** 永远在等的操作器。 */
    private static final class IdleOperator implements Operator {

        @Override
        public Outcome step() {
            return Outcome.WAITING;
        }

        @Override
        public String payloadJson() {
            return null;
        }

        @Override
        public String failureCode() {
            return null;
        }
    }
}

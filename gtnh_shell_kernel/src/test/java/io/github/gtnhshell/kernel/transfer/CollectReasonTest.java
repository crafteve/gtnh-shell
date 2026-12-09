package io.github.gtnhshell.kernel.transfer;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/**
 * 结束原因映射：检查结果三类各落一处，且用包含而不是相等。
 */
class CollectReasonTest {

    @Test
    void missingInputMeansNoInput() {
        assertEquals(CollectReason.NO_INPUT, CollectReason.ofCheck("insufficient_input"));
    }

    @Test
    void missingInputWithSuffixStillMeansNoInput() {
        assertEquals(CollectReason.NO_INPUT, CollectReason.ofCheck("insufficient_input_some_slot"));
    }

    @Test
    void noRecipeMeansNoInput() {
        assertEquals(CollectReason.NO_INPUT, CollectReason.ofCheck("no_recipe"));
    }

    @Test
    void otherCheckMeansStalled() {
        assertEquals(CollectReason.STALLED, CollectReason.ofCheck("insufficient_energy"));
        assertEquals(CollectReason.STALLED, CollectReason.ofCheck("machine_output_full"));
        assertEquals(CollectReason.STALLED, CollectReason.ofCheck("some_future_reason"));
    }

    @Test
    void unreadableCheckMeansEnded() {
        assertEquals(CollectReason.ENDED, CollectReason.ofCheck(null));
        assertEquals(CollectReason.ENDED, CollectReason.ofCheck(""));
    }
}

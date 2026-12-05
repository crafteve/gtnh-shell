package io.github.gtnhshell.mcp.lookup;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

/** Paging 的纯逻辑测试：边界与下一页指针。 */
class PagingTest {

    @Test
    void emptyResultYieldsEmptyWindow() {
        Paging paging = Paging.of(0, 0, 20);
        assertEquals(0, paging.from);
        assertEquals(0, paging.to);
        assertEquals(0, paging.size());
        assertNull(paging.nextOffset);
    }

    @Test
    void firstPageReportsNextOffset() {
        Paging paging = Paging.of(100, 0, 20);
        assertEquals(0, paging.from);
        assertEquals(20, paging.to);
        assertEquals(20, paging.nextOffset);
    }

    @Test
    void lastPageHasNoNextOffset() {
        Paging paging = Paging.of(100, 90, 20);
        assertEquals(90, paging.from);
        assertEquals(100, paging.to);
        assertNull(paging.nextOffset);
    }

    @Test
    void offsetBeyondTotalClampsToEnd() {
        Paging paging = Paging.of(100, 200, 20);
        assertEquals(100, paging.from);
        assertEquals(100, paging.to);
        assertNull(paging.nextOffset);
    }

    @Test
    void negativeOffsetStartsAtZero() {
        Paging paging = Paging.of(100, -5, 20);
        assertEquals(0, paging.from);
        assertEquals(20, paging.to);
        assertEquals(20, paging.nextOffset);
    }
}

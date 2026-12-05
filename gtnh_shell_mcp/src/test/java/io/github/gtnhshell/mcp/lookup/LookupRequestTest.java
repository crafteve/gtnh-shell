package io.github.gtnhshell.mcp.lookup;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

import io.github.gtnhshell.mcp.protocol.ToolExecutionException;

/** LookupRequest 的纯逻辑测试：校验错误码与规范化边界。 */
class LookupRequestTest {

    @Test
    void rejectsEmptyQuery() {
        ToolExecutionException error = assertThrows(
            ToolExecutionException.class,
            () -> LookupRequest.parse("   ", 0, 20));
        assertEquals("bad_query", error.getCode());
    }

    @Test
    void rejectsTooLongQuery() {
        String query = "a".repeat(LookupRequest.MAX_QUERY_LENGTH + 1);
        ToolExecutionException error = assertThrows(
            ToolExecutionException.class,
            () -> LookupRequest.parse(query, 0, 20));
        assertEquals("bad_query", error.getCode());
    }

    @Test
    void trimsQueryAndClampsBounds() throws ToolExecutionException {
        LookupRequest request = LookupRequest.parse(" iron ", -3, 999);
        assertEquals("iron", request.query);
        assertEquals(0, request.offset);
        assertEquals(ItemLookup.MAX_LIMIT, request.limit);
    }

    @Test
    void zeroLimitBecomesOne() throws ToolExecutionException {
        assertEquals(1, LookupRequest.parse("x", 0, 0).limit);
    }

    @Test
    void keepsValidValues() throws ToolExecutionException {
        LookupRequest request = LookupRequest.parse("iron", 5, 10);
        assertEquals("iron", request.query);
        assertEquals(5, request.offset);
        assertEquals(10, request.limit);
    }
}

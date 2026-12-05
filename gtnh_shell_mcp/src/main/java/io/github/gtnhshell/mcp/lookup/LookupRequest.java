package io.github.gtnhshell.mcp.lookup;

import io.github.gtnhshell.mcp.protocol.ToolExecutionException;

/**
 * 规范化后的检索请求：查询词、起始下标与返回条数都在这里校验一次。
 *
 * <p>
 * 纯逻辑，不引用游戏类，可在 JUnit 里直接测。
 * </p>
 */
public final class LookupRequest {

    /** 查询词最大长度。 */
    public static final int MAX_QUERY_LENGTH = 256;

    /** 规范化后的查询词。 */
    public final String query;

    /** 规范化后的起始下标。 */
    public final int offset;

    /** 规范化后的返回条数。 */
    public final int limit;

    /**
     * 构造请求。
     *
     * @param query  查询词。
     * @param offset 起始下标。
     * @param limit  返回条数。
     */
    private LookupRequest(String query, int offset, int limit) {
        this.query = query;
        this.offset = offset;
        this.limit = limit;
    }

    /**
     * 校验并规范化入参。
     *
     * @param rawQuery 原始查询词。
     * @param offset   原始起始下标。
     * @param limit    原始返回条数。
     * @return 规范化请求。
     * @throws ToolExecutionException 查询词为空或过长。
     */
    public static LookupRequest parse(String rawQuery, int offset, int limit) throws ToolExecutionException {
        String query = rawQuery == null ? "" : rawQuery.trim();
        if (query.isEmpty()) {
            throw new ToolExecutionException("bad_query", "Query must not be empty.");
        }
        if (query.length() > MAX_QUERY_LENGTH) {
            throw new ToolExecutionException("bad_query", "Query is too long (max " + MAX_QUERY_LENGTH + ").");
        }
        return new LookupRequest(query, Math.max(0, offset), Math.min(ItemLookup.MAX_LIMIT, Math.max(1, limit)));
    }
}

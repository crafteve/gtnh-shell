package io.github.gtnhshell.mcp.protocol;

/**
 * 预期的、可展示的工具失败，消息里绝不带凭证与内部异常细节。
 */
public final class ToolExecutionException extends Exception {

    /** 序列化版本。 */
    private static final long serialVersionUID = 1L;

    /** 错误码。 */
    private final String code;

    /**
     * 构造工具异常。
     *
     * @param code    错误码。
     * @param message 错误消息。
     */
    public ToolExecutionException(String code, String message) {
        super(message);
        if (code == null || !code.matches("[a-z0-9_]{1,64}")) {
            throw new IllegalArgumentException("Invalid tool error code");
        }
        this.code = code;
    }

    /**
     * 取错误码。
     *
     * @return 错误码。
     */
    public String getCode() {
        return code;
    }
}

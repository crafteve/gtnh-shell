package io.github.gtnhshell.mcp.protocol;

import java.util.Map;
import java.util.Objects;

/**
 * 与游戏无关的工具描述，参数结构只含 JSON 值。
 */
public final class ToolDefinition {

    /** 工具名。 */
    private final String name;

    /** 工具说明。 */
    private final String description;

    /** 输入参数结构。 */
    private final Map<String, Object> inputSchema;

    /** 是否只读：有副作用的工具必须显式标 false。 */
    private final boolean readOnly;

    /**
     * 构造只读工具定义。
     *
     * @param name        工具名。
     * @param description 工具说明。
     * @param inputSchema 输入参数结构。
     */
    public ToolDefinition(String name, String description, Map<String, Object> inputSchema) {
        this(name, description, inputSchema, true);
    }

    /**
     * 构造工具定义。
     *
     * @param name        工具名。
     * @param description 工具说明。
     * @param inputSchema 输入参数结构。
     * @param readOnly    是否只读。
     */
    public ToolDefinition(String name, String description, Map<String, Object> inputSchema, boolean readOnly) {
        this.readOnly = readOnly;
        if (name == null || !name.matches("[A-Za-z0-9_.-]{1,64}")) {
            throw new IllegalArgumentException(
                "Tool name must contain 1-64 letters, numbers, dots, dashes or underscores");
        }
        this.name = name;
        this.description = Objects.requireNonNull(description, "description");
        this.inputSchema = JsonValues.copyMap(Objects.requireNonNull(inputSchema, "inputSchema"));
        if (!"object".equals(this.inputSchema.get("type"))) {
            throw new IllegalArgumentException("Tool input schema must describe an object");
        }
    }

    /**
     * 取工具名。
     *
     * @return 工具名。
     */
    public String getName() {
        return name;
    }

    /**
     * 取工具说明。
     *
     * @return 工具说明。
     */
    public String getDescription() {
        return description;
    }

    /**
     * 取输入参数结构。
     *
     * @return 输入参数结构。
     */
    public Map<String, Object> getInputSchema() {
        return inputSchema;
    }

    /**
     * 取是否只读。
     *
     * @return 只读为 true
     */
    public boolean isReadOnly() {
        return readOnly;
    }
}

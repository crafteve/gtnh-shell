# MCP 工具说明 P0 修正计划

2026-12-13 · 用户已确认：「先修正最严重的几个问题」「构建验收后不用gametest，直接把打包好的新jar覆盖D:\Minecraft\[1.7.10]GTNH\minecraft\coretweaks\GTNH_292\.minecraft\mods里的两个老jar，我直接一边用一边测试」

## 执行计划（Agent 整理）

1. McpEndpoint.java 删除服务级只读提示，避免覆盖各工具实际能力。
2. ToolCatalog.java 将 job_cancel 显式标为非只读；共用分页与候选说明，仅 search_recipes 解释必需槽和断供，search_usages 只解释用途。
3. 在已有测试目录 mcp 下新增 ToolCatalogTest.java，回归取消标记与两类说明；CHANGELOG.md 的 mcp 节首记录变更。

风险与核对：防止用途仍继承断供判断或丢失共用规则；静态检查初始化链和差异，运行 buildAll 和单元回归，跳过 GameTest。工具参数、返回值、check 和 P1 不变。

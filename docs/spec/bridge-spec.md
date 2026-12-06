# 桥契约（kernel ↔ mcp）

> 状态：待批准（2026-12-06）· 本文件是两家唯一要一致的执行接口，改它先补用例。

## 为什么用「类名 + 方法 + JSON 字符串」

两个模组是独立工程：mcp 不能编译期依赖 kernel，否则只装 mcp 会崩。所以契约只靠四条对齐：类名、方法名、参数类型与个数、返回是字符串。

代价：类名或方法名一改就断，所以它们是冻结项。

## 冻结项

```
类：io.github.gtnhshell.kernel.bridge.KernelBridge
方法：public static String probeBlock(int dim, int x, int y, int z)
返回：JSON 文本，顶层必带 "v"
```

约束：

- `KernelBridge` 的静态初始化不许碰任何游戏类，否则 mcp 侧一反射就炸。
- mcp 侧必须用 `Class.forName(名字, true, McpMod.class.getClassLoader())`，不能依赖线程 context classloader。
- 首次调用成功即缓存 `Method` 与 `v`，之后不再反射查找。

## 版本

`"v": 1`。格式化改动（加字段）不必升版本；删字段、改语义、改错误码含义必须升，且 mcp 侧遇到不认识的版本返回 `bridge_mismatch`。

## 错误码

| 码 | 层 | 触发 |
|---|---|---|
| `kernel_absent` | 传输 | 找不到 `KernelBridge` |
| `bridge_mismatch` | 传输 | 方法签名不符 / `LinkageError` / 版本不认识 |
| `no_server` | 传输 | 服务端不存在 |
| `game_paused` | 传输 | 单人暂停，服务端不 tick |
| `busy` | 传输 | 待执行队列已满 |
| `timeout` | 传输 | 未在时限内完成 |
| `server_stopped` | 传输 | 在途时服务端停止 |
| `internal_error` | 传输 | 探针兜底捕获到的异常 |
| `dim_not_loaded` | 世界 | 维度未加载 |
| `chunk_not_loaded` | 世界 | 区块未加载 |
| `out_of_range` | 世界 | 坐标越界（含 y 不在 0..255） |

**两层的区别必须保留**：传输层表示「桥坏了」，mcp 侧抛 `ToolExecutionException`；世界层表示「那里现在没有东西」，是**正常结果**，带 `code` 与回显坐标直接返回。把区块未加载当成桥故障，会让 AI 误判整个系统坏了。

## 返回结构

字段按「有什么」出现，没有的不写。

| 字段 | 类型 | 说明 |
|---|---|---|
| `v` | int | 契约版本 |
| `dim` / `x` / `y` / `z` | int | 回显坐标 |
| `code` | string | 仅世界层失败时出现 |
| `block` | string | 方块身份 `block:<registryName>:<meta>` |
| `tile` | string | 方块实体类名；无方块实体时不写 |
| `gt.metaTile` | string | 元实体类名 |
| `storage` | bool | 有存储能力（`IInventory` 或 `IFluidHandler`） |
| `hatch` | bool | 是 GT 舱室（`MTEHatch` 子类） |
| `slots` | array | 槽位表 |
| `tanks` | array | 流体罐 |
| `gt` | object | GT 机器语义 |
| `me` | object | ME 总线标记 |
| `multi` | object | 多方块成员坐标 |
| `errors` | array | 各组兜底捕获到的异常 |
| `truncated` | array | 被截断的组与总数 |

`slots` 元素：`address`（角色 + 1 基序号，如 `in-1`）、`i`（容器下标）、`role`（`input`/`output`/`circuit`/`special`/`unknown`）、`valid`、`item`、`n`、`max`。

`tanks` 元素：`i`、`role`（`input`/`output`/`unknown`）、`fluid`、`amount`、`capacity`。

`gt` 元素：`inputStart`、`outputStart`、`circuitSlot`、`specialSlot`、`recipeMap`、`progress`、`maxProgress`。

## 身份格式

与 `identity-spec.md` 一致：物品恒带 meta（`item:minecraft:iron_ingot:0`），流体 `fluid:<name>`，方块 `block:<registryName>:<meta>`。探针返回的身份必须能直接喂给 `find_resources`。
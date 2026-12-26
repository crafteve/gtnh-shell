# 桥契约（kernel ↔ mcp）

> 状态：已定稿（2026-12-26，v6）· 本文件是两家唯一要一致的执行接口，改它先补用例。
>
> v3 增补：`probe`、`listItems`、`findItems` 三个门面方法与对应操作码 5/6/7。
> v4 增补：`move`、`clean`、`setCircuit` 三个门面方法与操作码 8/9/10。
> v5 增补：`collect` 门面方法与操作码 11。
> v6 增补：`move` 增加颜色重载；内核网络版本 4，拒绝旧服务端静默忽略颜色。

## 为什么走网络包

两家是独立工程，mcp 不能编译期依赖 kernel；同时服务端才是唯一权威，客户端只应发请求、收结果。
所以：**内核注册一条通道，mcp 不注册通道，通过反射调内核的客户端门面借用它。**

一个通道名只能有一个主人（FML 对重名直接抛 `That channel is already registered`）。

## 冻结项

```
类：io.github.gtnhshell.kernel.bridge.KernelBridge
方法：
  public static String listBindings(String console)
  public static String jobStatus(String console, String job)
  public static String jobCancel(String console, String job)
  public static String jobList(String console)
  public static String probe(String console, String target, int dim, int x, int y, int z, String depth)
  public static String listItems(String console, String target, String channel, boolean merge, boolean nbt, int offset, int limit)
  public static String findItems(String console, String query, int matched, String idsJson, String target, String channel, boolean merge, boolean nbt, int offset, int limit, int sourceLimit)
  public static String move(String console, String from, String to, String item, long count, String nbt, String fromSlot, String toSlot, String fromHatch, String toHatch, int steps)
  public static String move(String console, String from, String to, String item, long count, String nbt, String fromSlot, String toSlot, String fromHatch, String toHatch, String toColor, int steps)
  public static String clean(String console, String from, String to, String scope, int kindsLimit, long maxItem, long maxFluid, int steps)
  public static String setCircuit(String console, String target, int circuit)
  public static String collect(String console, String target, String to, String expectJson, String channel, int idleTicks, int stepsLimit)
返回：JSON 文本，顶层必带 "state"
```

`findItems` 的 `idsJson` 是 JSON 数组文本（如 `["item:minecraft:iron_ingot:0"]`）；桥已经把查询词筛成 id，内核不做字符串匹配。

### 机器能力与投料（v6）

- 名称按实时类型、结构、序号和配方电压生成，不作地址。机器保留 `displayName`，提供 `machineType`、`multiblock`、`mode`、`recipeMap`、`tier` 和 `energyHatchTiers`。未知不能当成满足要求。
- `probe` 的 `virtualCircuit` 用于判断能否直接设置选路电路，不替代消耗品；`cleanroom` 报环境状态、是否满足、洁净度百分比和原因，不保证配方能启动。仓的 `colorId` 按 GT 染料编号（-1 未染色、0 黑、1 红、15 白），`color` 用规范名；`sharedWith` 仅覆盖同控制台已加载机器，不改变权限。
- `move` 的 `toColor` 仅用于多方块目标，物品、流体通用。可选名和用例见 `machine-cases.json`。省略时只自动投未染色仓，明确指定目标仓槽则不限颜色；两者都给必须一致，冲突不取料。容量不足不跨色。旧重载等价于传 null。新桥不可用旧重载绕过颜色安全要求。清场和收取仍处理所有颜色。非法颜色（含空串）或非多方块传色返回 `bad_argument`，颜色冲突返回 `color_conflict`，`hatchColors` 按 `{hatch,color}` 配对列出候选。
- `sharedWith` 按 `{id,name,hatch}` 标记对方绑定和仓键；`hatchCoverage` 给出 `hatches`、`shared`、`checkedBindings` 和 `incompleteIds`。`virtualCircuit` 各项包含 `hatch`、`slot`、`supported`、`circuit`、`status`；单方块仓键为 null。超净间 `requirementMet` 未知或不适用为 null，`cleannessPercent` 为 0–100 或 null。
`collect` 的 `expectJson` 同理，是主产物名单的 JSON 数组文本；空串表示不检查。

约束：

- `KernelBridge` 的静态初始化不许碰任何游戏类；游戏类只出现在方法体内。
- mcp 侧必须用 `Class.forName(名字, true, McpMod.class.getClassLoader())`，不能依赖线程 context classloader。
- 首次调用成功即缓存 `Method`，之后不再反射查找。
- 通道名 `gtnh_shell_kernel`（原版限制通道名最多二十字符）。

## 包

| 包 | 方向 | 字段 |
|---|---|---|
| `RequestMessage` | 客户端 → 服务端 | `version`、`requestId`、`op`、`args`（JSON 文本） |
| `AcceptMessage` | 服务端 → 客户端 | `requestId` |
| `ResultMessage` | 服务端 → 客户端 | `requestId`、`payload`（完整结果 JSON） |

`requestId` 由客户端生成，形如 `r-3f9a1c7b`，**一次工具调用一个**，同时就是工单号。
它不复用、不去重：TCP 同连接内不丢包也不重复投递，同一个号不会第二次到达服务端。

## 操作码

| 码 | 名称 | 是否入队 |
|---|---|---|
| 1 | `LIST_BINDINGS` | 是 |
| 2 | `JOB_STATUS` | 否，当场作答 |
| 3 | `JOB_CANCEL` | 否，当场作答 |
| 4 | `JOB_LIST` | 否，当场作答 |
| 5 | `PROBE` | 是 |
| 6 | `LIST_ITEMS` | 是 |
| 7 | `FIND_ITEMS` | 是 |
| 8 | `MOVE` | 是 |
| 9 | `CLEAN` | 是 |
| 10 | `SET_CIRCUIT` | 是 |
| 11 | `COLLECT` | 是 |

## 执行模型

- 收包在主线程（原版收包由 `MinecraftServer.tick()` 里的网络分发完成），所以校验与查世界都在主线程。
- 入队后由每个 tick 的 `ServerTickEvent(END)` 轮转推进：**游标轮转**，不做队头阻塞。
- 预算：每个控制台每 tick 八毫秒，单次访问最多十六步；全服每 tick 二十毫秒强制停手。
- 操作器返回 `DONE / CONTINUE / WAITING / FAILED`；`WAITING` 表示在等外部条件，不占预算，
  且**同一项一个 tick 最多推进一次**：一个 tick 内已等待的项会被跳过，全部在等时立刻收手。
- 控制台区块卸载或方块被拆：该队列整队作废，每一项都以 `console_not_loaded` 收尾。

## 结果表

服务器全局一张，按 `requestId` 存终态结果，**只有主线程读写**，无锁。

| 规则 | 值 |
|---|---|
| 保留 | 统一三十分钟，不看是否被读过 |
| 条数上限 | 全局 512，单控制台 128 |
| 总量上限 | 16 MB（按字符数乘二估算） |
| 到限 | 淘汰最旧一条并打警告日志，绝不静默丢 |

不放控制台里：区块卸载是临时的（走远、传送），「已经做完的事」不该跟着消失。

## 两层错误

**传输层**（桥坏了）→ mcp 抛 `ToolExecutionException`，工具返回 `isError`。

| 码 | 触发 |
|---|---|
| `kernel_absent` | 找不到 `KernelBridge` |
| `bridge_mismatch` | 方法签名不符 / 版本不认识 / `LinkageError` |
| `no_server` | 通道未建或玩家未进世界 |
| `game_paused` | 单人暂停，服务端不 tick |
| `timeout` | 两秒内连受理回执都没收到 |
| `internal_error` | 门面自身兜底捕获到的异常 |

**世界层**（那里现在没有东西）→ 正常内容，`state: "failed"` 加 `code`。

| 码 | 触发 |
|---|---|
| `console_not_loaded` | 令牌查不到、世界核对失败、或队列因卸载作废 |
| `busy` | 该控制台队列已满（十六项） |
| `bad_argument` | 参数缺失或类型不对 |
| `bad_op` | 不认识的操作码 |
| `bad_request` | 结果表里的记录不属于这个控制台 |
| `job_unknown` | 结果不存在或已过期（附「动作可能已执行」提醒） |
| `bad_target` | 库存目标既不是保留字也不是合法绑定 id |
| `ae_offline` | 目标只要 ME 网络，但节点不活跃或网络无电 |
| `not_a_machine` | 绑定目标不是 GT 单方块或多方块控制器 |
| `not_formed` | 多方块没有成形 |
| `machine_running` | 机器正在加工，清场与配电路都拒绝 |
| `bad_circuit` | 电路号不在 0–24 |
| `not_configurable` | 机器没有任何虚拟电路板槽 |
| `write_failed` | 写虚拟电路板槽时 GT 抛异常 |
| `same_endpoint` | 来源与目标是同一端点且同一位置 |
| `bad_slot` | 槽位键不存在或越界 |
| `source_short` | 来源数量不够（严格模式一件不搬） |
| `dest_full` | 目标装不下（严格模式一件不搬） |
| `dest_rejected` | 目标拒收这种内容 |
| `too_many_kinds` | 来源内容种类超过 kindsLimit |
| `too_much_item` | 单种物品超过 maxItem |
| `too_much_fluid` | 单种流体超过 maxFluid |
| `no_target` | 没接 ME 网络且绑定表里没有可用容器 |
| `source_increased` | 清场过程中来源数量变多（外部补料） |
| `unexpected_output` | 值守收产物：`expect` 一笔都没命中 |
| `machine_missing` | 值守收产物：目标机器不在了；精确码在 `detail` |
| `unloaded` | 目标世界或区块未加载（不自动加载） |
| `internal_error` | 操作器抛异常 |

绑定与操作不要求目标与控制台在同一维度：每个绑定按自己记录的维度取服务端已经加载的世界，未加载时返回 `unloaded`，不自动加载世界或区块。旧码 `dimension_mismatch` 已停用。

## 状态

| 值 | 含义 |
|---|---|
| `done` | 完成，结果随包带回 |
| `running` | 已受理但两秒内没完成，带 `job` |
| `failed` | 失败，带 `code` |
| `cancelled` | 被取消 |

## 返回结构

`run_list_bindings`：

```json
{"state":"done","console":"f79ca730-…","dim":180,"x":-24,"y":64,"z":18,
 "revision":12,"count":9,
 "bindings":[{"name":"assembler-1","dim":180,"x":-20,"y":64,"z":18}]}
```

`job_status` / `job_cancel`：结果表里的原文，或 `{"state":"running","job":"r-…"}`，或 `job_unknown`。
运行中若操作器提供了进度明细（目前只有 `run_collect`），`running` 还会带上 `rounds`、`collected`、
`unexpected`、`machine`（阶段与进度）、`idleTicks`、`elapsedSeconds`。取消时若操作器提供了现场，
`cancelled` 也会带上同样的明细字段。

`job_list`：`{"state":"done","console":…,"running":[{"job":…,"state":"queued"}],"completed":[{"job":…}]}`。

`run_move`：

```json
{"state":"done",
 "from":{"id":"b-…","name":"箱子"},"to":{"id":"ae","name":"ME 网络"},
 "item":{"id":"item:minecraft:iron_ingot:0","name":"铁锭"},
 "moved":16,"sourceLeft":0,
 "steps":[{"toSlot":"5","count":16}],"stepsTotal":1,"stepsTruncated":false}
```

`run_clean`：

```json
{"state":"done","from":"b-…","targets":["ae","b-…"],
 "steps":[{"kind":"circuit","id":"h-8f3a","previous":5,"changed":true},
          {"kind":"item","id":"item:minecraft:iron_ingot:0","to":"ae","requested":13,"moved":13}],
 "stepsTotal":2,"stepsTruncated":false,"skipped":[],
 "movedItems":13,"movedFluid":0}
```

`run_set_circuit`：

```json
{"state":"done","target":"b-…","circuit":5,"kind":"multiblock",
 "hatches":[{"id":"h-8f3a","previous":3,"current":5,"changed":true},
            {"id":"h-9c11","previous":5,"current":5,"changed":false}],
 "changedCount":1,"skipped":[]}
```

`run_collect`（值守收产物，操作码 11）：

```json
{"state":"done","reason":"no_input","rounds":12,
 "inputs":[{"kind":"item","id":"item:minecraft:iron_ingot:0","name":"铁锭","count":2}],
 "inputsTotal":1,"inputsTruncated":false,
 "collected":[{"kind":"item","id":"item:minecraft:iron_ingot:0","name":"铁锭","count":768}],
 "unexpected":[],
 "machine":{"phase":"idle","check":"insufficient_input","shutdown":null,"circuit":5},
 "stepCount":12,
 "steps":[{"kind":"item","id":"item:minecraft:iron_ingot:0","to":"ae","requested":64,"moved":64}],
 "stepsTotal":12,"stepsTruncated":false}
```

运行中由 `job_status` 带回：

```json
{"state":"running","job":"r-…","rounds":7,
 "collected":[…],"unexpected":[],
 "machine":{"phase":"running","progress":{"now":120,"total":500},"check":"success"},
 "idleTicks":0,"elapsedSeconds":96}
```

参数：

| 参数 | 缺省 | 说明 |
|---|---|---|
| `console` | 必填 | 控制台令牌 |
| `target` | 必填 | 机器绑定 id：单方块机器或已成形多方块控制器 |
| `to` | 先 ME 网络再绑定容器 | `ae` 或绑定 id；机器不能作目标 |
| `expect` | 空 | 契约 id 数组，只作告警；前缀必须与 `channel` 兼容，否则 `bad_argument` |
| `idleTicks` | 20 | 连续多少 tick 没看到 running 算停 |
| `channel` | `all` | `item` 或 `fluid` 或 `all` |
| `stepsLimit` | 20 | 回执最多列几条步骤，0 表示不列，上限 200 |

**没有总时长、也没有总轮次参数**：收多少由料决定，一个配方跑几百秒、整批收一小时以上都属正常，
按时长或按量收手都会让工单在正确工作的时刻错误退出。收场只有两种——机器停住（`idleTicks`）、
人工 `job_cancel`。

`inputs` 是输入侧快照，只在终态与取消回执里出现（`running` 不带，省得长任务每步扫输入）：
按 id 汇总，最多列 20 种，超出时 `inputsTruncated` 为真、`inputsTotal` 给真实种数。
它的用途是让 AI 分辨「料用完了」还是「料还在但机器不跑」。

单方块的 `check` 在空闲时会被 GT 清空，所以它的 `reason` 实际上只会出现 `ended`（或取消时的
`cancelled`）；`no_input` 与 `stalled` 只对有多方块检查结果的情况有效。定位依据是 `inputs` 与
`machine` 现场，不是 `check`。

`reason` 词表：

| reason | 含义 |
|---|---|
| `no_input` | 检查结果含 `insufficient_input` 或 `no_recipe`，没料了 |
| `stalled` | 检查结果其它非空值，缺电或输出满 |
| `ended` | 检查结果读不到 |
| `cancelled` | 被取消 |
| `unexpected_output` | expect 一笔都没命中，同时有名单外产物 |
| `machine_missing` | 机器被拆、区块卸载、未成形或维度不符；精确码在 `detail` |
| `dest_full` | 所有目标都装不下 |

失败时 `state` 为 `failed`，`code` 与 `reason` 同名；`machine_missing` 的精确世界层码放 `detail`。
成功时 `state` 为 `done`。取消走信封的 `cancelled`，明细里同样带 `reason`、`rounds`、清单与步骤。
## 流程

```
工具调用 → 端点参数校验 → 门面组包 → 客户端网络线程 → 服务端网络线程（只入队）
→ 主线程 networkTick：版本/参数/控制台/世界核对/队列容量 → 建操作器 → 入队 → 回受理
→ 下一 tick：轮转推进 → 完成写结果表 + 发结果包
→ 客户端按 requestId 唤醒 → 工具返回 JSON
```

## 身份格式

与 `identity-spec.md` 一致：物品恒带 meta（`item:minecraft:iron_ingot:0`），流体 `fluid:<name>`，
方块 `block:<registryName>:<meta>`。探针返回的身份必须能直接喂给 `search_items`。

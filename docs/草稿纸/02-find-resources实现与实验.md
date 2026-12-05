# 02 find_resources 物品检索实现与实验

状态：已确认（2026-12-05）
日期：2026-12-05
目标：实现 MCP 工具 `find_resources`，直接复用 NEI 搜索解析器做物品/流体检索，并在游戏内用英文环境验证。

## 一、目录结构

新增包：`io.github.gtnhshell.mcp.lookup`

```
gtnh_shell_mcp/src/main/java/io/github/gtnhshell/mcp/
├─ ToolCatalog.java              注册 hello 与 find_resources，分发执行
├─ lookup/                       ★ 本次新增
│  ├─ ItemLookup.java            检索入口：解析查询词 → 过滤 → 排序 → 去重 → 分页 → 物化
│  ├─ StackCodec.java            物品栈 → 契约 id / 显示名 / 内含流体
│  └─ LookupQueue.java           单线程查询队列（依据 01 号实验）
└─ dev/RecipeQueryProbe.java     01 号实验脚手架（保留）
```

依赖方向：`ToolCatalog` → `lookup` → `protocol`（错误码）。`lookup` 不引用 MCP 端点，端点也不引用 `lookup`。

## 二、查找逻辑

1. 检查 `ItemList.loadFinished`，否则返回 `not_ready`；
2. 查询词非空且 ≤256 字符，否则 `bad_query`；
3. 取过滤器：
   - 若首字符是 ALWAYS 模式的搜索前缀（`$` 矿词、`#` tooltip、`&` 标识），剥掉前缀后只交给该 provider；
   - 否则交给 `SearchField.searchParser.getFilter(query)`（NEI 原生解析，含 `@模组`、通配、`r/正则/`）；
4. 遍历 `ItemList.items`，用 `filter.matches` 收集命中（单条异常跳过）；
5. 按 `StackCodec.keyOf` 排序（物品`id:meta` / 流体名），同键去重；
6. 分页（offset/limit，limit 默认 20、最大 50），只物化当前页；
7. 查询跑在 `LookupQueue` 单线程上，工具线程最多等 4 秒。

## 三、返回结构

```json
{
  "query": "molten stainless steel",
  "total": 2,
  "offset": 0,
  "limit": 10,
  "items": [
    { "id": "fluid:molten.stainlesssteel", "name": "Molten Stainless Steel" },
    { "id": "item:gregtech:gt.metaitem.99:306", "name": "Molten Stainless Steel Cell",
      "fluid": "fluid:molten.stainlesssteel" }
  ]
}
```

- `id` 一律契约格式（`item:<registryName>:<meta>` / `fluid:<name>`），可直接喂给后续 R/U；
- `name` 是当前语言显示名；
- `fluid` 只在“物品内含流体”时出现（GT 单元、胶囊），让模型优先用流体 id 查配方；
- `nextOffset` 只在还有下一页时出现。

## 四、测试结果（英文环境，GTNH 2.9.0）

| # | 查询 | total | 结果 |
|---|---|---|---|
| 1 | `iron_ingot` | 1 | `item:minecraft:iron_ingot:0` |
| 2 | `molten stainless steel` | 2 | 流体 + 单元（单元带 `fluid` 字段） |
| 3 | `molten stainless` | 2 | 同上 |
| 4 | `$ingotIron` | 3 | Ironwood / Magnetic Iron / Iron Ingot |
| 5 | `$ingot` | 469 | 各类锭 |
| 6 | `&minecraft:iron_ingot` | 1 | 按标识精确命中 |
| 7 | 空查询 | — | `bad_query` |
| 8 | `molten` + offset 9999 | 831 | 空列表，total 不变 |
| 9 | `molten` | 831 | 流体显示物 |
| 10 | `@gregtech` | 14397 | 模组过滤 |
| 11 | `*casing` | 827 | 通配 |
| 12 | `r/.*casing$/` | 628 | 正则（NEI patternMode=1） |

## 五、遇到的问题

### 1. 空查询返回 internal_error 而不是 bad_query
`LookupQueue.submit` 的 `Future.get` 会把 `ToolExecutionException` 包成 `ExecutionException`，
端点看不到业务错误码。修复：`LookupQueue` 解包 `ExecutionException` 的 cause 再抛。

### 2. GTNH 默认配置下 `$` `#` `&` 前缀失效
NEI 的 `getPrefixes()` 只收集 `SearchMode.PREFIX` 的 provider；GTNH 的 `client.cfg` 把
`oreDictSearchMode` / `tooltipSearchMode` / `identifierSearchMode` 都设为 `0`（ALWAYS），
于是前缀字符不被识别，整串 `$ingotIron` 被当普通文本 → 0 命中。
`@` 是 PREFIX 模式，所以一直正常。
修复：`ItemLookup.filterFor` 对 ALWAYS 前缀做直通（剥前缀、只交给该 provider），
语义与玩家直觉一致；PREFIX 前缀仍交给 NEI 解析器。

### 3. dsh 侧工具表不刷新（已解决）
游戏重启后端点已有 `find_resources`，但 dsh 的 mcp-client 仍只认 `hello`：无状态 HTTP 没有持久连接，
客户端不感知服务器重启。实测：**改 profile 的 `cordis.patch.yml` 里 mcp-gtnhshell 的一个字段（如
toolCallTimeoutMs）再改回去**，触发 reconcile 后 mcp-client 会重连并重新 `tools/list`，
新工具随即出现在会话工具表，不需要重启宿主。之后 dsh 直接调用 `mcp__gtnhshell__find_resources` 验证通过。

### 4. 联调脚本等待条件的坑
`test-km.ps1` 在构建阶段还没删旧日志，按“日志含 endpoint”判断会读到上一轮的日志，
误判为已就绪。之后改为“日志时间戳晚于本次启动时间”再判断。

## 六、自动化测试

### JUnit（纯逻辑，不需要游戏）

抽出三个纯逻辑类：`LookupRequest`（入参校验）、`Paging`（分页窗口）、`LookupIds`（契约 id 拼装）。
用例在 `src/test/java/io/github/gtnhshell/mcp/lookup/`：

| 测试类 | 用例数 | 覆盖 |
|---|---|---|
| LookupRequestTest | 5 | 空查询、超长、trim、offset/limit 夹取、错误码 |
| PagingTest | 5 | 空结果、首页、末页、越界、负 offset |
| LookupIdsTest | 2 | 物品/流体 id 拼装 |

运行：`gradlew.bat :gtnh_shell_mcp:test`，12/12 通过。

### gametest（进游戏断言）

新增 `dev/ResourceGameTests.java`：等 `ItemList.loadFinished` 且已进世界，再过 100 tick，
直接调 `ItemLookup` 跑 8 条用例，日志输出 `[gt] PASS/FAIL` 与 `[gt] RESULT n/m`。

开关：`-PtestCase=1` → 系统属性 `gtnhshell.gametest`；脚本入口 `tool/test-km.ps1 -Case`。

| 用例 | 断言 |
|---|---|
| iron_ingot | total=1 且含铁锭 id |
| molten_stainless_steel | 含 `fluid:molten.stainlesssteel`，且存在带 `fluid` 字段的物品 |
| oredict_ingotIron | `$ingotIron` 至少 1 条且含铁锭 |
| identifier_iron_ingot | `&minecraft:iron_ingot` total=1 |
| mod_gregtech | `@gregtech` total ≥ 1000 |
| wildcard_casing | `*casing` total ≥ 1 |
| empty_query_rejected | 空查询返回 `bad_query` |
| offset_beyond_total | offset 9999 时 items 为空、total 不变 |

2026-12-05 15:15 实测：**8/8 通过**。

## 七、后续

1. 配方工具 `find_recipes` / `find_usages` 复用同一队列与返回体；
2. 配方结果按机器分组分页（见讨论结论）。

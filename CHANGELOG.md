# 未发布（kernel-0.0.6 / mcp-0.0.7）

## kernel

- [2026-12-26 09:13] 值守收产物按回执上限保留搬运明细，长工单不再逐笔积存，实际总数和截断标志不变；清场在预检成功时一次性清电路。

- [2026-12-25 10:04] 修好控制台跨维度不能绑定机器的问题：绑定杖核对控制台时不再要求与玩家在同一世界，改为核对杖上保存的维度、坐标与控制台自己的世界实例；绑定、解绑、绑定列表、探针、库存检索、搬运、清场、收产物与设置电路统一按每条绑定的维度查找服务端已加载世界，未加载报 unloaded 且不自动加载。绑定杖的提示数量与世界高亮改为读取服务端同步的绑定快照，跨维度与同维度显示一致，旧绑定杖无需重新配对；内核协议版本升到 3。
- [2026-12-13 00:24] 修好「正常机器被报成六个工具全缺」：GT 维修仓的六个开关是「刚用工具修过」的一次性信号，`checkMaintenance()` 转给控制器后立刻清零，按仓读必然全缺；改成读控制器自己的维修开关，且只在这台机器做维护检查（`shouldCheckMaintenance()`）时读。仓级的 `missing` 字段随之删除。
- [2026-12-12 22:13] 修好储物抽屉这类容器读到的物品永远只有 64 个：`IInventory` 按物品栈报数会被 `getMaxStackSize()` 截断，读取时改用抽屉自己的 `getDrawerCount()` / `getDrawer(i).getStoredItemCount()` 校正真实数量；压缩抽屉一格背后是多个子抽屉、口径对不上，这时不认，仍按原读数报。探库存、探方块内容、搬运视图三处同源生效。
- [2026-12-12 21:56] 修好单方块机器的进料罐抽不出来：GT 的 `drain` 只认产物罐（`mFluidOut`），取液时先走 `drain`、不够的部分再从 `getFillableStack()` 补，与物品槽不走 `allowPutStack` 同一个口径；搬运与清场一起生效，储罐这类单罐方块仍走原路。
- [2026-12-10 11:40] 值守收产物终态与取消回执新增 `inputs`（输入侧快照，最多 20 种，超出给 inputsTruncated 与 inputsTotal），用于分辨「料用完了」还是「机器卡住」。
- [2026-12-10 11:40] 电路读取：空电路槽按 0 号记，只有真正读不到才是 null；单方块与多方块共用同一套读写路径。
- [2026-12-10 11:40] 移除值守收产物的轮次上限：收多少由料决定，`rounds` 只作统计，不参与判定。
- [2026-12-09 23:55] 新增值守收产物操作器与判定核心：机器运行中按槽收输出，空闲判停，不设总时长与总轮次上限。
- [2026-12-09 23:55] 队列支持长等待：WAITING 的项一个 tick 最多推进一次，全部在等时立刻收手。
- [2026-12-09 23:55] 工单可上报进度：新增操作器进度与取消明细两个默认方法，job_status 与 job_cancel 在操作器提供明细时带回现场。

## mcp

- [2026-12-13 20:50] 移除服务级只读声明，将 `job_cancel` 标为非只读，修正必需槽不可行的判断说明，并从 `search_usages` 移除断供判断。
- [2026-12-13 10:50] `run_probe` 与 `run_collect` 的主描述补 `check` 口径：与 `shutdown` 是两个字段、单方块恒为 null、取值是开放集合（不认识按 idle 看）、不带参数；docs/02 的 `check` 常见值表补齐并加说明，docs/04 的 stalled 读法同步。
- [2026-12-10 20:06] 流体槽位改为与物品一致的平级多选 `any` / `anyTotal`，`n` 取 FluidStack.amount；同一槽的流体候选无主次，按 fluid id 去重。
- [2026-12-10 20:06] 工具说明与教程补齐 run_probe 输出字段、库存 `channel` 整键省略与数量字符串口径。
- [2026-12-10 18:57] 配方查询返回统一包 `results`：单目标与批量同形状；批量逐项容错，坏目标只让该项带 `error`。摘要补 `groupTotal`，`recipeCount`/`machineCount` 改 `recipeTotal`/`machineTotal`，三处 `truncated` 改名为 `groupsTruncated` / `previewsTruncated` / `recipesTruncated`。
- [2026-12-10 18:57] `search_items` 支持契约 id 直通；工具说明与教程同步批量口径、id 优先、`any` 槽位与 `results` 形状。
- [2026-12-10 18:32] 批量查询：run_find_items 支持 `queries`（最多 32 个，合并成一张表并给 matchedByQuery）；search_recipes / search_usages 支持 `targets`（最多 16 个，返回 results[]）。
- [2026-12-10 18:29] 配方槽位改为平级候选 `any` / `anyTotal`（单候选也是长度 1 的数组，取消 id/name/alts/altTotal）；摘要模式默认只给类型清单，预览改名为 `previews` 并带 `truncated`；明细模式补 `truncated`。
- [2026-12-10 17:08] 配方槽位改读 NEI `PositionedStack.items`：透出多选候选（`alts` / `altTotal`，按 id:meta 归并、上限 16），催化剂按 `stackSize == 0` 判定；GT 路输入同样走 NEI，输出仍读 GT 原始配方。
- [2026-12-10 11:40] run_collect 去掉 maxRounds 参数，与内核口径同步。
- [2026-12-09 23:55] 接入 run_collect 工具（操作码 11），支持 expect 名单、idleTicks、channel。

# 0.0.1

- [2026-12-04 21:00] 搭架子：聚合根 + kernel/mcp 空工程 + Agent/README/MIT。

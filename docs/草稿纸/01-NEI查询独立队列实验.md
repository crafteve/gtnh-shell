# 01 NEI 配方查询独立队列实验

状态：已确认（2026-12-05）
日期：2026-12-05
目标：验证「独立单线程队列连续跑 NEI 的 R/U 查询」是否可行、结果是否与主线程一致、耗时差多少。

## 背景

NEI 的配方查询（玩家按 R/U）默认在主线程跑：`GuiCraftingRecipe.getCraftingHandlers` / `GuiUsageRecipe.getUsageHandlers`
内部把串行 handler 放在调用线程、并行 handler 提交到 `ItemList.forkJoinPool`。
MCP 工具线程不能直接调它们，最初设想是「投主线程 tick 队列」，代价是受 tick 节奏和主线程卡顿限制。

备选方案二选一（用户拍板）：
- A 全量缓存（进世界后把全部配方物化成倒排表）——**否决**：输入空间是任意 ItemStack（NBT/矿辞/流体），用途方向没有全量接口，缓存证明不了「全」。
- B 独立队列现查——**采纳**，本实验验证它。

## 方法

脚手架：`gtnh_shell_mcp/src/main/java/io/github/gtnhshell/mcp/dev/RecipeQueryProbe.java`（保留，可重跑）
开关：`-PtestProbe=1` → 系统属性 `gtnhshell.queryProbe`；脚本入口 `tool/test-km.ps1 -Probe`

流程：
1. 等 `ItemList.loadFinished` 且已进世界，再过 100 tick；
2. 挑 10 个物品样本（铁锭、木板 meta0、羊毛 meta14、第一个带 NBT 的物品、矿辞 plankWood 代表、GT 方块、AE2 物品、面包、火药、流体显示物品）+ 10 个流体样本（`FluidRegistry` 前 10 个，包成 `ItemFluidDisplay`）；
3. 主线程组：每 tick 跑一个样本的 R+U；
4. 队列组：单线程执行器（`gtnhshell-recipe-probe`）连续跑同样 20 个样本；
5. 两组都直接调 NEI 公开查询入口，与玩家按键同一条路径；记录每次耗时、handler 数、配方总数、handler id 集合、异常。

## 结果（2026-12-05 14:05，GTNH 2.9.0 基线）

| 组 | 查询次数 | 自身总耗时 | 平均 | 最大 | 墙钟（含调度） | 异常 |
|---|---|---|---|---|---|---|
| 主线程逐 tick | 40 | 1859 ms | 46 ms | 348 ms（首查冷启动） | 2035 ms | 0 |
| 单线程队列 | 40 | 1011 ms | 25 ms | 44 ms | 1015 ms | 0 |

一致性：**SAME 20/20**（20 个样本的 handler 集合与配方总数逐项相同）。
倍率：1859 / 1011 ≈ **1.84 倍**（日志里 `speedup=1x` 是整数除法显示 bug）。

观察：
- 主线程首查 348ms 是冷启动（类加载/NEI 懒初始化），之后 10~25ms；
- 队列组接手时已热，无尖峰；
- GT 那几个构造函数里碰 `Minecraft.getMinecraft().thePlayer` 的 handler 在工作线程**未炸**；
- 样本覆盖普通物品、meta 变体、NBT、矿辞、GT 机器、AE2、食物、流体（含 molten 类）。

## 结论

独立单线程队列可以当配方查询的执行方式：语义与 R/U 同路径、零异常、结果一致、不占主线程、比逐 tick 串行快约 1.8 倍。

## 边界

- 只测「查询本身」，不测 GUI/overlay/聊天提示等非查询路径（不关心）；
- 未覆盖：世界切换期间查询、NEI 配方重载期间查询、并发多查询（队列本来就是串行）；
- 未覆盖：超时/中断行为（NEI 查询不可中断，正式实现只能用截止时间丢弃结果）。

## 重跑方式

```powershell
.\tool\test-km.ps1 -KeepUp -Probe
# 日志：gtnh_shell_mcp/run/client/logs/km-test.log，抓 [rq] 行
```

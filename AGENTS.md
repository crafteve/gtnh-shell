# AGENTS.md

在本仓库干活的 Agent：先读本文件。给人看的讨论记录在 docs 里，不在这里。

## 项目概述

gtnh-shell 是 GTNH 1.7.10 的 AE2 附属。内核在服务端管 AE 网络与机器之间的资源进出；桥在客户端把 NEI 配方与物品供给 AI，也可独立当知识库用。

技术栈：MC 1.7.10 / Forge 10.13.4.1614 / GTNHGradle 2.0.33 / 只支持 Java 17 以上（`enableModernJavaSyntax = modern`，`forceToolchainVersion = 17`，daemon 跑在 JDK 25 上）。一个仓库、两个独立模组，复合构建（根只做聚合）。

| 模组 | modid | 包名 | 版本 | 跑在哪 |
|---|---|---|---|---|
| 内核 | `gtnh_shell_kernel` | `io.github.gtnhshell.kernel` | 各自的 `modVersion`，tag 打 `kernel-x.y.z` | 双端：服务端权威、唯一有副作用；客户端只做放置渲染、界面与绑定表同步 |
| 桥 | `gtnh_shell_mcp` | `io.github.gtnhshell.mcp` | 各自的 `modVersion`，tag 打 `mcp-x.y.z` | 客户端（只读；内核无 MCP、无端口、无令牌） |

边界：不猜配方；不接管机器（配方、能量、加工时间一律不动）；端点之间可以直连搬运（机器、箱子、储罐都算端点），但每个端点都必须能被查询到；配方与物品 id 查询只在桥里做，不进内核。

## 仓库结构

```
gtnh-shell/                        ← 聚合根（只传话，不放模组逻辑）
├─ gtnh_shell_kernel/              ← 服务端权威，唯一副作用
│   ├─ src/main/java               ← 游戏代码（地址树、动作层、执行层以后落这里）
│   ├─ src/main/resources          ← mcmod.info（游戏里显示的名片）
│   ├─ settings.gradle.kts        ← 报户口
│   ├─ gradle.properties           ← 身份证（modid、包名、版本）
│   ├─ build.gradle.kts            ← 菜单
│   └─ dependencies.gradle         ← 进货单（AE2、GT 硬依赖以后加在这里）
├─ gtnh_shell_mcp/                 ← 客户端只读，零副作用，可独立
│   ├─ src/main/java               ← 游戏代码（NEI 查询、MCP 端口以后落这里）
│   ├─ src/main/resources          ← mcmod.info
│   └─ settings / props / build / deps  ← 与内核对称，各自独立一套
├─ docs/                           ← 结论文档（NN-标题编号，定稿的经验与结论，可当依据）
├─ docs/spec/                      ← 两家唯一共识（身份写法 + 用例数据，两家测试各跑一遍）
├─ docs/草稿纸/                    ← 过程讨论（NN-标题编号，未定稿，不当约束）
├─ gradle/ + gradlew               ← 全仓共用一套 wrapper
└─ .tmp/                            ← 临时区（参考拷贝只读，验证草稿），可删可重建，不提交
```

运行归属（认准，别装错边）：kernel 两端都装——服务端放权威逻辑，客户端放放置渲染、界面与绑定表同步；mcp 只装客户端。单机两家同装，专用服务器只装 kernel 的服务端侧。

## 构建与测试

终端用 PowerShell 7。每条命令执行前先配好 JDK：

```
$env:JAVA_HOME = "C:\Program Files\Java\jdk-25.0.4.1"
```

（注意：`C:\Program Files\Java\jdk-25` 是个空壳目录，用 `jdk-25.0.4.1`。GTNHGradle 的 settings 插件要求运行时 25 以上，代码按 Java 17 写。）

| 任务 | 命令（在仓库根执行） |
|---|---|
| 全部构建 | `.\gradlew --no-daemon buildAll` |
| 单家构建 | `.\gradlew --no-daemon buildKernel` / `buildMcp` |
| 全部测试 | `.\gradlew --no-daemon testAll` |
| 修格式 | `.\gradlew --no-daemon :gtnh_shell_kernel:spotlessApply` |
| KM 一键联调 | `.\tool\test-km.ps1`（`-KeepUp` 留服不杀） |
| 整合包一键测试 | `.\tool\test-pack.ps1 -Case -World TEST`（`-SkipBuild` 只换 jar 不构建，`-KeepUp` 留服） |

`build` 自带 spotless + checkstyle；格式挂了用 `spotlessApply` 修，别手改规则。每家也能用根的 wrapper 在自己目录里单独构建。

本地起服一律走 `tool/` 脚本，不要手拼 `runClient17` 长命令（`-I`、`-x`、`--no-configuration-cache`、`-PtestWorld` 缺一个就起不来）。`tool/local-jdk17.init.gradle` 只在命令行用 `-I` 显式引用。

游戏内 MCP 联调走 dsh 插件 **dsh-mcp-gtnhshell**（包在 `D:/DSH/dsh-mcp-gtnhshell`，设置页「GTNH Shell」）。
它自己持有连接，不再往 profile 里写死 `dsh-mcp-client` 行，所以**刷新工具表不用重启 dsh，也不用再改 profile 配置触发 reconcile**：

- 模型侧：调用工具 `refresh_gtnhshell`（重建连接 + 重新 `tools/list`，返回工具数与新增/移除）。
- 人工侧：设置页「刷新工具」，或 `POST http://127.0.0.1:61925/plugins/dsh-mcp-gtnhshell/refresh`（端口取当前 GUI URL）。
- 后端接口：`GET /state`（连接状态与工具数）、`POST /test`、`GET /tools`、`POST /save`、`POST /clear-override`、`POST /import-default`，全部仅回环可访问。

令牌两层：默认测试令牌从 `gtnh_shell_mcp/run/client/config/gtnhshell.properties` 导入后固定保存；临时覆盖令牌在设置页手填、可清除。两者只存 `$DSH_HOME/storages/gtnhshell-mcp.json`，不进 profile，也不进本仓。

联调顺序：`.\tool\test-pack.ps1 -Case -World TEST -KeepUp`（日志出现端点就绪即可）→ 刷新工具 → 会话出现 `mcp__gtnhshell__*`。
注意刷新后**同一步**里再调旧工具名会报 `unknown tool`，下一步自动恢复，不是故障。

## 惯例

- modid / 文件夹用下划线（`gtnh_shell_kernel`）；FML 不认杠。包名小写连写（`io.github.gtnhshell.kernel`）。
- 版本各走各的；tag 带前缀（`kernel-0.0.1`、`mcp-0.0.1`）。CHANGELOG 见文档规范。
- 两家之间不私拉引用（软链接、相对路径跨目录读源码一律不许）。要共识只走 `docs/spec`。
- 新建包、新建目录先写进计划（含放哪、为什么、归谁管），批了再建。
- 所有东西都在本仓内；参考拷贝只进 `.tmp/`。隔壁 `D:\DSH\ae2vf-1.7.10` 与 `.tmp/gtnh-mcp-ref` 同为本项目只读参考，不进本仓、不提交。不许整删 `.tmp/`，只动自己新建的文件。
- shell 留但做减法：不做完整 shell，`while` / `for` 不同时上。`help` 是产品面：一命令一条目，每条有能粘贴跑的例子；报错指到 `help <命令>`。开发纪律不许塞进 help 输出。

## 文档地图

- `docs/spec/` —— 有约束力的契约。改它要在计划里单列并获批。
- `docs/` 根 —— 结论文档，编号 `NN-标题`。定稿的经验、踩过的坑、可复用的配方，能当依据引用。
- `docs/草稿纸/` —— 过程讨论与未定稿的想法。不许当约束引用；定稿后结论迁到 `docs/` 根。
- 本文件是唯一约束源。计划落盘进仓库并提交，不只停在对话里。

## 代码规范

- 命名：类 PascalCase、方法字段 camelCase、常量 UPPER_SNAKE、包小写。行为类以 `-er` / `-or` 结尾，数据类用名词后缀；record 与 enum 不共用同一后缀。布尔参数不传裸值，超时写成 `timeoutTicks` 这类带单位的名字。
- 提到类型名必标种类：`Xxx`（class/record/enum/method/field），不让读者猜。
- 一致性：同一动作全仓一种写法；成对操作（save/load、register/unregister）必须成对，异常路径也要对称收尾；零残留（注释掉的代码、死字段、孤儿资源、无期限 TODO 不许留）；共用动作只写一份，出现第二份就收口。
- 失败语义：游戏循环内用返回码，不抛异常；降级必须留痕，禁止静默成功；外部输入与网络包在边界校验一次，内部直接信任。
- 注释：全中文、句号结尾；每个类与公开方法写 Javadoc（为谁加的、为什么、前后置条件、副作用）；只写意图不复述代码；不用 emoji。
- 数据与结构：不可变优先；资源身份以 AE 堆栈为准，不自造类型；存档读写对称、键名常量化；包即层，包名只用单数领域名词，禁 `util/common`；依赖不成环；客户端代码不许漏进服务端。
- 网络与编码：服务端重校验客户端一切输入；改包结构先升协议版本；全仓 UTF-8 无 BOM，见到乱码按失败重做。

## 工作规范

- **铁律：没有用户的明确放行（「开写」「执行」「开始做」这类话），一行代码、一个资源文件都不许写。** 查代码、读文档、讲方案、列文件清单、贴设计、问问题都可以；只要用户还没说放行，`write` / `edit` 一律不碰源码与资源。**例外：`docs/草稿纸/` 下的讨论文档可以随时写**——它记录的是讨论，不是交付物。用户说过「先确认」「别写」之后尤其要守住——擅自开工一次就足以让用户失去信任，不可原谅。

- 先计划后执行：查代码与文档 → 写计划（改哪些文件、为什么、验证方式、风险）→ 等确认 → 照计划执行并自查。新建包、改数据结构要在计划里逐项列，卡住先问。
- **任何改动之后，只要 `build` 是绿的就必须提交**，不要攒着等验收。提交与验收是两件事：先落进仓库，验收发现问题再单独提交修复。
- 验证与提交：`buildAll` 绿了才提交，一次提交一件事；提交前 `git status` 确认干净。核心逻辑优先写成可独立验证的纯函数，再进游戏验。
- 审查：大改动与重构用严格评审 skill 收口；先分清是重构（行为不变）还是改行为。
- 游戏测试：Agent 自测走自动化（进世界 + 指令验收），不靠手点 GUI；请用户测时给清单（编号、前置、步骤、预期、回归面）。
- 派活：方向没写死不开工；机械的类型替换批量做，不逐文件磨。
- 说人话：用户是 Java 与模组开发新手，对计算机与 Java 高阶知识不熟悉；解释先给结论、用大白话，英文术语第一次出现时配中文说明，不堆黑话。

## 文档规范

- 本文件是唯一约束源；改它要在计划里单列并获批，计划外不动。
- `docs/` 根：结论文档，文件名 `NN-标题`（号不复用），开头三行状态/日期/一句话目标；只写已定稿的结论与可复用的经验（命令配方、踩过的坑、判定标准），能当依据引用；实现细节仍进代码注释。
- `docs/草稿纸/`：过程讨论与未定稿的想法，同样 `NN-标题` 命名；条目标来源（用户已确认/想法待确认/Agent建议/已推翻）。定稿后结论迁到 `docs/` 根，草稿原样保留、不覆盖不删除。
- `docs/spec/` 是契约：改契约先补用例，两家测试同跑。
- CHANGELOG 共用一本、两家各一节；每条 `[YYYY-MM-DD HH:mm] 一句话`，新条插节首。
- 实现细节进代码注释与对应文档，不进本文件。

## Git

- Conventional Commits + 模组 scope（`feat(kernel): ...`、`fix(mcp): ...`），中文描述可以。
- 绿了才提交；默认只 commit 不 push，没有用户当轮明确说推就不推。
- 不提交 `run/`、`build/`、`.gradle/`、`.idea/`、`.tmp/`。
- 分支：远端与主分支未定，定了补这一句；两家同仓同分支走，不各建分支。
- scope 用模组名：`feat(kernel)`、`fix(mcp)`、`docs(spec)`。

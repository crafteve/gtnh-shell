# gtnh-shell

GTNH 1.7.10 AE2 附属：shell 指令驱动工厂。

- `gtnh_shell_kernel`：服务端内核（权威、有副作用）。
- `gtnh_shell_mcp`：客户端桥（只读，从 NEI 查配方与物品，可单独用）。

状态：搭架子中，设计见 `Agent.md`，细节待 09 落定后迁移。

构建：modern 路线（Java 17+），复合构建，根只聚合。

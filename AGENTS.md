# Another Widget · Agent 入口

当前授权止于 Phase 0.5。先读 [交接包](docs/handoff/README.md)，再读 [产品契约](spec/README.md)、[约束](docs/handoff/CONSTRAINTS.md)、[任务表](docs/handoff/WORK_PACKAGES.md) 和 [验证记录](docs/handoff/VALIDATION.md)。Phase 0 是历史审计，旧迁移计划已暂停。Gemini Swarm 尚未获准启动。实现由用户分配，GPT/Codex 独立审查。

1. 开始前运行 `git status -sb`、`git log -3 --oneline`，确认任务 ID、已批准的输入版本、唯一写入目录和基线哈希。工作树有他人变更时保留，不重置、覆盖或自动暂存。每个工作包独立分支或 worktree，显式列出提交路径。禁止未经授权推送。
2. Before 固定为 `1f4004c811df2620b3ce039d3798f3682c22b887`。保留两个 Provider 组件、尺寸、用户数据、应用身份和签名连续性。禁止直接改基线、验收阈值和历史断言来让实现通过。规格错误单独提案。
3. 在隔离副本中按 [BASELINE](docs/handoff/BASELINE.md) 构建。先跑 `python3 -B qa/contracts.py`。运行时脚本仅限明确指定的全新模拟器，不能对用户真机运行写入、覆盖或清理命令。不得上传真实凭据、账户、定位、日历、签名或日志。
4. 报告代码差异、测试命令、证据路径、状态和未覆盖范围。旧代码能在新系统启动不等于已升级目标平台。若未收到实施授权，提交评审或测试证据后停止。

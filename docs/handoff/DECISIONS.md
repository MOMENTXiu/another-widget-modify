# 决策登记

| ID | 结论 | 状态与责任 |
|---|---|---|
| D01 | 原修改整体 WIP，固定 1f4004c，无标签；Phase 0.5 收尾经用户授权推送 main，云端结果待验证 | 用户确认 |
| D02 | 暂停升级与重构，先建立规格和 Before | 用户确认 |
| D03 | Gemini 负责未来实现，GPT/Codex 独立评审，用户决定启动 | 用户确认分工，未授权开工 |
| D04 | 采用 TSV 稳定 ID、标准 Python、现有 JUnit 与 AndroidJUnitRunner、GitHub Actions | Phase 0.5 工程选择。未更换任何应用依赖 |
| D05 | 139 → 同代码测试版 140 验证升级流程，纯测试 init script，不占用正式发版编号 | 实验选择，不含跨 schema 或真实用户数据 |
| D06 | 历史缺陷逐项比较，桌面像素与应用参考截图分开 | 工程策略，跨指纹阈值待更多设备校准 |
| D07 | `compile 37 / target 37 / min 36`；迁至 Room 并彻底移除 Realm 与 RS（0 历史 `.so`，仅留 Google 16 KB 对齐 `libandroidx.graphics.path.so`）；桌面保持 RemoteViews；配置页采用 Jetpack Compose（Material 3 Expressive + 动态取色 + 首页/外观实时预览 + EN/zh-CN/zh-TW 三语）并采纳 [05 设计稿](../modernization/05-ui-design-proposal.md) 信息架构；移除 Play Billing 内购与占位 Firebase/Crashlytics（保留本地诊断日志） | 已落地并合入 `main`（`v2.3.5-hikamod.1` / `c33254a`，2026-12-16） |
| D08 | K01 Release 资源、K05 字号与备份边界、K06/K07 调度与候选缺陷全部修复并经多轮 Codex Headless（`gpt-6.3-astra`, `high`）独立审查签收 | 已落地并合入 `main`（`v2.3.5-hikamod.1` / `c33254a`，2026-12-16） |

# 决策登记

| ID | 结论 | 状态与责任 |
|---|---|---|
| D01 | 原修改整体 WIP，固定 1f4004c，无标签；Phase 0.5 收尾经用户授权推送 main，云端结果待验证 | 用户确认 |
| D02 | 暂停升级与重构，先建立规格和 Before | 用户确认 |
| D03 | Gemini 负责未来实现，GPT/Codex 独立评审，用户决定启动 | 用户确认分工，未授权开工 |
| D04 | 采用 TSV 稳定 ID、标准 Python、现有 JUnit 与 AndroidJUnitRunner、GitHub Actions | Phase 0.5 工程选择。未更换任何应用依赖 |
| D05 | 139 → 同代码测试版 140 验证升级流程，纯测试 init script，不占用正式发版编号 | 实验选择，不含跨 schema 或真实用户数据 |
| D06 | 历史缺陷逐项比较，桌面像素与应用参考截图分开 | 工程策略，跨指纹阈值待更多设备校准 |
| D07 | API 37、min 36、Realm 版本、是否改库、UI 技术栈和视觉方向 | 待用户决策。[工具链实验](../modernization/02-dependency-audit.md) 与 [设计稿](../modernization/05-ui-design-proposal.md) 仅供参考 |
| D08 | 开启现代门槛、迁移顺序、验收缺陷修复与历史行为差异、远端保护规则 | 由用户与独立审查者批准后执行 |

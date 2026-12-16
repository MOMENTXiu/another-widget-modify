# Handoff · Another Widget

## 快照与目标

2026-12-16，main，Phase 0.5。项目是自维护 Fork。现阶段交接可独立复现的旧版行为、规格、测试和验收边界。原 Android 17 增量升级、依赖更换和 UI 重构暂缓。没有启动实现集群。

## 接手顺序

1. [项目状态](PROJECT_STATE.md) → [约束](CONSTRAINTS.md) → [决策](DECISIONS.md) → [S00 决议](S00_DECISION_RECORD.md)。先区分用户要求、旧行为和未确认提案。
2. [架构索引](ARCHITECTURE.md) → [产品规格](../../spec/README.md) → [场景表](../../spec/ACCEPTANCE.md)。按领域进入源代码。
3. [Before 复现](BASELINE.md) → [实测与缺口](VALIDATION.md) → [设备 SOP](DEVICE_SOP.md) → [已知问题](KNOWN_ISSUES.md)。
4. [执行顺序](EXECUTION_PLAN.md) → [工作包](WORK_PACKAGES.md) → [独立评审](REVIEW.md) → [就绪报告](READINESS.md)。

## 已完成与下一步

Phase 0 的八份审计文件由 b8b0a47 固定。经用户授权，原 11 项未提交工作整体进入 1f4004c。其后的 Phase 0.5 只增加测试、CI、证据和说明。引入新代码前，先用本次交接版本复建参考，再由用户决定后续路线。不得把 [旧迁移建议](../modernization/06-migration-plan.md) 直接当任务单。

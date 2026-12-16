# Handoff · Another Widget

## 快照与目标

2026-12-16，`main` = `c33254a`，tag `v2.3.5-hikamod.1`（`versionCode 140`）。项目是自维护 Fork。已完成 M1–M3 现代化重构（`compileSdk 37 / targetSdk 37 / minSdk 36`、Gradle 9.6 / AGP 9.5.3 / Kotlin 2.2 / Room 替代 Realm / 纯软件阴影 / Jetpack Compose M3 Expressive 配置页与真实微件预览 / EN+简中+繁中三语 / Target 37 调度与权限流），经多轮 Codex Headless（`gpt-6.3-astra`, `high`）独立审查与 Android 17 真机验证后合入 `main` 并推送 `origin`。

## 接手顺序

1. [项目状态](PROJECT_STATE.md) → [约束](CONSTRAINTS.md) → [决策](DECISIONS.md) → [S00 决议](S00_DECISION_RECORD.md)。
2. [架构索引](ARCHITECTURE.md) → [四层架构蓝图](CLIENT_ARCHITECTURE_BLUEPRINT.md) → [产品规格](../../spec/README.md) → [场景表](../../spec/ACCEPTANCE.md)。
3. [Before 复现](BASELINE.md) → [实测与缺口](VALIDATION.md) → [设备 SOP](DEVICE_SOP.md) → [已知问题](KNOWN_ISSUES.md)。
4. [执行顺序](EXECUTION_PLAN.md) → [工作包](WORK_PACKAGES.md) → [独立评审](REVIEW.md) → [就绪报告](READINESS.md)。

## 历史基线说明

Phase 0 的八份审计文件由 `b8b0a47` 固定，Before 参考基线由 `1f4004c` 固定，`baseline/`、`spec/` 与 `qa/` 保持只读对照。后续新需求在 `main` 基础上开独立分支/worktree 推进，并保持 129+ JVM 单测、`lintVitalRelease`、`qa/contracts.py` 与 16 KB `zipalign` 全绿。

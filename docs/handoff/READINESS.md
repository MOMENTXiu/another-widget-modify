# Modernization Readiness & Release Status

**2026-12-16：`v2.3.5-hikamod.1`（`versionCode 140` / `c33254a`）已完成 M1–M3 重构、多轮 Codex Headless 独立审查与 Android 17 真机调试，已合入 `main` 并推送 `origin`。**

| 检查面 | 状态 | 判据 |
|---|---|---|
| 可定位参考版本 | PASS | Before 固定 `1f4004c`；现役发布 `c33254a`（tag `v2.3.5-hikamod.1`） |
| 产品契约与保护资产 | PASS | `python3 -B qa/contracts.py` PASS；双 Provider 与 117 偏好键完整保留 |
| 构建、单测与 Release Lint | PASS | `assembleDebug testDebugUnitTest assembleRelease` PASS（**129/129** JVM 单测，`lintVitalRelease` 0 Fatal） |
| 16 KB 原生合规 | PASS | 0 历史 Realm/RS `.so`；Debug/Release 通过 `zipalign -c -P 16 -v 4`；Android 17 真机 `pageSizeCompat=0` |
| 真机核心与选择页验证 | PASS | Android 17 真机 `7c451aa7` 覆盖安装、冷启动、Compose 主/子页、三语、权限与 7 个 `SlimAdapter` 选择页均 0 崩溃 |
| 云端 CI 适配与正式签名发布 | PENDING | `.github/workflows` 仍为旧 JDK 11 / legacy 配置，待按 JDK 21 / modern 门禁单独升级；正式签名打包另行授权 |

## 后续事项

1. 按需将 `.github/workflows` 从旧 JDK 11 / legacy 门禁升级为 JDK 21 / SDK 37 / modern 门禁（K09）。
2. 按需在独立任务中移除 Room `allowMainThreadQueries()` 临时桥接、补跑无 HVF 限制环境下的 A17 模拟器回归。
3. 清理已合入的临时 worktree（`/Volumes/Memo_Temp/Dev/Projects/aw-modernization`）与本地分支 `modernize/s01-foundation`（待用户确认）。

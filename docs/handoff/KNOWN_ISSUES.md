# 问题与风险账本

仅有对应机器证据的失败纳入 Legacy 允许集。以下风险并不授予任何新的豁免。

| ID | 状态（2026-12-16 `v2.3.5-hikamod.1`） | 证据与影响 | 解除条件 / 后续说明 |
|---|---|---|---|
| K01 Release | RESOLVED (`915e160`) | 已清理 43 条多余翻译与 5 张孤立夜间图片，`lintVitalRelease` 0 Fatal 通过 | 保持无新增 `MissingDefaultResource` / `ExtraTranslation` |
| K02 Debug Lint | RESOLVED (`90a4da8`+) | AGP 9.5.3 / Kotlin 2.2.10 升级后 `assembleRelease` 与 `lintVitalRelease` 0 Fatal | 持续随构建门禁回归 |
| K03 16 KB | RESOLVED (`bb5b060` / `a6b35cc`) | 已移除 Realm 与 RenderScript（0 历史 `.so`），仅留 16 KB 对齐 `libandroidx.graphics.path.so` 1.1.0；Debug/Release 均通过 `zipalign -c -P 16 -v 4`，Android 17 真机实测 `pageSizeCompat=0` | 正式签名包发布前复验一次 |
| K04 数据 | RESOLVED (`f0bee00` / `f9c83df` / `2fb9023`) | 已迁至 Room 2.8.5（含 `1.json` schema、单事务原子替换与 `(id, startDate)` 游标保留），不删旧 Realm 文件原件 | 后续移除 `allowMainThreadQueries` 临时桥接 |
| K05 字体与备份 | RESOLVED (`442c04d` / `0edac3b`) | 已取消冷启动误校正大字号，生产恢复接入 `validateModern` + `restore_pending_reconcile` 崩溃恢复 | 保留旧版 `LegacyContractTest` 兼容 |
| K06 调度 | RESOLVED (`5f883e0` / `cc3d9d0` / `2fb9023`) | 修复 `setEventUpdate` 时间比较、`NotificationListener` 撤销 ID、重复事件闹钟碰撞、撤权清缓存；迁至 WorkManager 与 `canScheduleExactAlarms()` 降级 | 长期 Doze / 重启矩阵待持续观察 |
| K07 来源与候选 | RESOLVED (`442c04d` / `5f883e0` / `2fb9023`) | 修复共享 `Mutex` + `weatherConfigGeneration`、同区刷新、首定位、夜间问候 `hour >= 22 || hour < 5`、电量优先级、专属事件有效判定 | 129 项 JVM 单测持续回归 |
| K08 平台 | RESOLVED (`bebc3cb` / `ba0dff9` / `c40d0c4`) | target 37 / min 36，`exported`、55 处 `PendingIntent`、`APPWIDGET_CONFIGURE`、`enableEdgeToEdge()`、预测返回、Android 17 `6L*w*h` 位图预算、HTTPS / Auto Backup 排除密钥及全仓 16 处 `SlimAdapter` Kotlin 2.2 兼容均已落地 | 16 KB 模拟器自动回归与 HyperOS 桌面手势矩阵按需补跑 |
| K09 发布链 | PARTIAL | 已移除 Billing 与占位 Firebase；远端 GitHub Actions workflow 仍保留旧 JDK 11 / legacy 策略，待单独升级为 JDK 21 / modern 策略 | 单独更新 `.github/workflows` 并在干净 Runner 复核 |

具体源码依据见 [架构](../modernization/01-architecture-audit.md)、[Native](../modernization/03-native-compatibility.md) 和 [UI 清单](../modernization/04-ui-semantic-inventory.md)。不允许根据此表直接更改规则。

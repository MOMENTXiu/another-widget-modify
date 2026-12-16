# 架构接手图

以 [四层客户端架构蓝图](CLIENT_ARCHITECTURE_BLUEPRINT.md) 为现役权威，[Phase 0 架构审计](../modernization/01-architecture-audit.md) 保留为 `1f4004c` 历史对照。源码路径相对 `app/src/main/java/com/tommasoberlose/anotherwidget`。

| 关注面 | 现役所有者与输出（`v2.3.5-hikamod.1`） | 交叉检查 |
|---|---|---|
| 启动与装配 | `AWApplication` → `di/AppContainer`、`SettingsRepository`、Room `EventDatabase`、`DebugLogger`、冷启动 `restore_pending_reconcile` 恢复 | 仅修复非法非正字号，不再强制压低合法大字号（K05） |
| 全局设置（Ability） | `core/state/SettingsRepository`（单权威 `StateFlow<SettingsSnapshot>`、`runWriteLocked`、单调 `weatherConfigGeneration`）封装 117 个 Kotpref 键 | UI/ViewModel 禁止直接写 `global.Preferences` |
| 配置界面（Presentation / Activity） | `MainActivity` → `ui/compose/navigation/AnotherWidgetNavHost` → `ui/compose/screens/*` + `ui/compose/viewmodel/*` + `ui/compose/components/{SettingsComponents,RealWidgetPreview}` | Compose Material 3 Expressive + EN/zh-CN/zh-TW 三语 + `APPWIDGET_CONFIGURE` 渲染确认协议；二级选择页保持显式 `object : SlimInjector<T>` |
| 实时微件预览 | `RealWidgetPreview`（首页 + 外观页顶部响应式置顶）→ `WidgetHelper.runWithCustomTypeface`（共享懒加载 `HandlerThread`）→ `MainWidget.getWidgetView`（主线程 inflate） | 与桌面共用 `StandardWidget` / `AlignedWidget` 渲染管线 |
| 系统日历与持久化 | `db/{EventDatabase,EventDao,EventEntity,EventSyncStateEntity,EventRepository,EventSelectionEngine}` + `core/scheduling/BackgroundWorkers`（`CalendarSyncWorker`）+ `UpdateCalendarService` | 单事务原子替换与 `(id, startDate)` 游标保留；不删磁盘旧 Realm 文件；撤权/关闭即时清缓存 |
| 天气与定位 | `core/weather/WeatherRefreshController`（共享 `Mutex` + `SettingsRepository.currentGeneration()`）+ `core/location/LocationWorkPolicy` + `WeatherNetworkApi` + `LocationService` + `TimeZonesApi`（HTTPS） | 手动位置完全绕开定位服务；`usesCleartextTraffic="false"` |
| 第二行与调度 | `core/rules/GlanceCandidateEngine` + `core/scheduling/SchedulingPolicy` + `WorkManager`（`ExistingPeriodicWorkPolicy.UPDATE`）+ `AlarmHelper`（`canScheduleExactAlarms()` 降级）+ `NotificationListener` | 保留 `receivers.NotificationListener` FQCN；无 `GlobalScope` |
| 桌面与阴影 | `MainWidget` / `WideWidget` → `RemoteViewsBitmapBudget`（`6L * bounds.width() * bounds.height()`，热区优先去重）→ `StandardWidget` / `AlignedWidget` / `ClockWidget`；`ImageHelper` 纯软件 `BlurMaskFilter` | 保留两套 Provider FQCN、4×1/5×1 尺寸与 `onEnabled`/`onDisabled` 闹钟配对；零 Realm/RS `.so` |
| 备份与隐私 | `BackupSchema` + `BackupManager.validateModern` + SAF + `res/xml/{data_extraction_rules,backup_rules}.xml` | `Preferences.xml` 已排除出 Android Auto Backup / D2D；密钥永不导出 |

I 仍保持单模块 `:app`；按 Feature 与四层职责组织代码，不拆多余 Gradle 模块。

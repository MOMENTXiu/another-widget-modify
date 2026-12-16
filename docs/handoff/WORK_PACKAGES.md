# Gemini Swarm 工作包候选

本表限定未来分工，不构成开工许可。所有测试场景名取自 [验收表](../../spec/ACCEPTANCE.md)。目录相对源码包，res、Manifest 和 Gradle 以应用或项目根为准。每包只允许写下列范围和新建的本包专属测试。现有保护资产由评审方控制。交付一律附变更清单、测试报告、已知差异与回退步骤。顺序相同且无依赖的包才可并行。

| ID / 顺序 | 目标与唯一所有者 | 允许写入 | 输入规格 | 必须遵守的接口 | 依赖 | 验收标准 | 必跑 | 交付物 |
|---|---|---|---|---|---|---|---|---|
| S00 / 1 | 契约管理员冻结口径 | 独立提案目录，批准后独立契约提交 | README、SETTINGS、问题表 | 稳定 ID、状态、证据版本 | G0、用户路线 | 每个差异有归类和裁决，无隐式豁免 | contracts、test_gates | 版本清单和争议决议 |
| S01 / 2 | 构建负责人建立获批基座 | 根与 app Gradle、wrapper、版本声明、K01 缺失默认资源与多余翻译清理 | BASELINE、S00 决议、依赖审计 | applicationId、namespace、37/37/36、AGP 9/KSP、Compose + Room 依赖、移除 Realm/RS/Billing/占位 Firebase | S00、平台批准 | K01 Release 零 Fatal，可重复构建，无未审遗留 SDK | host、全部 JVM、依赖图 | 工具版本矩阵和构建产物 |
| S02 / 3 | 核心负责人冻结共享状态 | global、models、MainViewModel 的接口，禁止直接改库格式 | DATA、SETTINGS | 属性 ID、键、类型、Event 十字段、Actions 与状态读写 | S01 | 无键丢失、未改变语义，消费者编译通过 | SET、DATA、全 JVM | 版本化接口和调用方清单 |
| S03 / 3 | 设计系统负责人定义共用组件 | 获批后仅共享 Compose M3 Expressive 主题、动态取色（回退 `#0092CA`）、预览容器和公共组件 | S00 决议、05 设计稿、APP、LOOK | 色彩角色、间距、状态、回调及无障碍 | S00、S01、设计确认 | 不写业务状态，不改变桌面 RemoteViews 资源 | APP、LOOK、浅深和大字 | Compose 组件样例与交互契约 |
| S10 / 4 | 持久化负责人迁至 Room 并保护历史数据 | db、Room Entity/DAO/Database 与 `EventRepository` 专属代码（移除 Realm）。依赖声明由 S01 提交 | DATA、K04、S00 决议 | Event 十字段存取、游标、重复实例、不删旧 Realm 原件、回退 | S02、S00 数据库决议 | 零 `.so` 原生依赖，两次重开内容一致，损坏输入不删原件 | DATA、CAL、升级与回退 | Room 等价测试与失败策略 |
| S11 / 4 | 备份负责人保持 v1 | helpers/BackupManager、BackupSchema | DATA、SETTINGS | Document、校验计划、确认写入与通知 | S02 | 81/83 集合、密钥排除和无效值跳过 | SET、DATA、LOC | 往返样本与兼容表 |
| S12 / 4 | 天气负责人维护数据源 | WeatherHelper、WeatherCache、WeatherNetworkApi、LocationHelper、LocationService | BUSINESS_RULES、BACKGROUND | 小时快照、位置模式、区域 ID、错误输出 | S02 | 固定整点、TTL、同区和跨区可重复，无真实请求 | WX、LOC、全部定位测试 | 模拟响应与时序证据 |
| S13 / 4 | 候选负责人维护排序 | GlanceProviderHelper、MediaPlayerHelper、NotificationListener、问候和电量 helper | BUSINESS_RULES | 候选 ID、可用性、排序和点击描述 | S02 | 首个可用项、过滤、关闭与过期可验证 | ROW、MEDIA、BAT、NOTIFY、FIT | 候选决策表与样本 |
| S14 / 5 | 日历负责人保证实例筛选 | CalendarHelper、UpdateCalendarService | DATA、BUSINESS_RULES | 事件接口、时间窗、权限与筛选结果 | S02、S10 | 重复、跨日、筛选和撤权按裁决 | CAL、DATA、BG | 固定事件集与边界测试 |
| S15 / 6 | 调度负责人协调触发 | receivers 中调度接收器、EventListenerJob、AlarmHelper | BACKGROUND | 广播身份、Job ID、Alarm 创建撤销、后台入口 | S12、S13、S14 | 重复调度幂等，拒绝和重启不会丢关键路径 | BG、LOC、CAL、重启 | 调度清单与设备证据 |
| S16 / 6 | 图像负责人处理图标阴影 | ImageHelper、BitmapHelper、独占图标资源 | WIDGET、LOOK、Native 审计、S00 决议 | 移除 `android.renderscript.*`，以纯软件 Bitmap/BlurMaskFilter 实现输入图、alpha、偏移、裁切和透明层 | S01、S02 | 零 `.so` / 无额外 JNI，阴影差异获解释 | LOOK、视觉、ZIP/ELF | 图像对照与零原生库证据 |
| S17 / 7 | Widget 负责人维护桌面 | ui/widgets、WidgetHelper、IntentHelper、专属布局及两个 provider XML | WIDGET、BUSINESS_RULES | 组件名、ID 并集、尺寸、点击及预览 | S11–S16、架构变动另批 | 双绑定、缩放、热点与主体通过，不互相污染 | HOST、LOOK、TAP、CLK、Launcher | 两 Provider 结果和位图预算 |
| S18 / 8 | 页面负责人逐页迁移 Compose | 独占 Compose 页面、状态适配与预览接线，按 05 设计稿信息架构组织。排除主入口和共享导航 | SETTINGS、05 设计稿、S00 决议 | S03 Compose 组件、即写或确认、返回手势与预览回调，移除已下线内购入口 | S03、S17 | 逐页证明条件、默认、取消与副作用 | SET、APP、相关域验收 | 每页独立变更和 Compose UI 证据 |
| S19 / 9 | 整合负责人串行装配 | Manifest、AWApplication、MainActivity、MainFragment、导航、共用 strings | 全部规格及各包接口清单 | 配置结果、生命周期、系统回调、资源 ID | 所有已批准包 | 冷启、双入口、覆盖升级、回退可重复 | 全 host 和 runtime、手工矩阵 | 可复验集成头与变体 |
| R20 / 10 | GPT/Codex 独立审查 | 仅评审记录，发现问题退回原包 | REVIEW、manifest、批准差异 | 基点、候选、测试版本、证据哈希 | S19 | 无阻断项，未测项明确，用户决定放行 | 独立完整重跑及负控 | 审查结论和剩余风险 |

未列文件默认不在任务范围。S19 可按依赖提前提供独立接线提交，但写入权不分散。若某包不在获批路线中，由 S00 在分派前记录哪些接口沿用旧版，不能直接省去相应测试。S02 不改变数据库，S10 不改共享模型。S16 不改构建开关，S01 独立接收其变更请求。

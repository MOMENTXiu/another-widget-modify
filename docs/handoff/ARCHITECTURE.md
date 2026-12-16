# 架构接手图

以 [Phase 0 架构与数据流](../modernization/01-architecture-audit.md) 为主。下表定义变更时必须联合检查的边界。源码路径相对 app/src/main/java/com/tommasoberlose/anotherwidget。

| 输入 | 当前所有者与输出 | 交叉检查 |
|---|---|---|
| 冷启动与包更新 | AWApplication → Kotpref、Realm、日志、主题、字号 | 初始化在页面之前。先检查数据副作用 |
| 全局设置 | global/Preferences → MainViewModel、Activity 监听、页面直接写入、MainFragment 预览 | 双导航图、即时落盘、300ms 预览合并不等于桌面刷新限流 |
| 系统日历 | services/UpdateCalendarService、EventListenerJob → db/EventRepository → Event 与 nextEventId | 权限、查询、筛选、翻页和点击共享游标 |
| 位置和预报 | LocationChangeReceiver、LocationService 与 WeatherReceiver → WeatherHelper、WeatherCache、WeatherNetworkApi | 两条独立周期，区域身份、缓存与展示单位分离 |
| 第二行 | 通知监听、媒体、电池、Fit、闹钟、问候 → GlanceProviderHelper → 两套布局 | 选择顺序与点击判断需一并核验。此处 Glance 是信息候选概念 |
| 桌面 | MainWidget / WideWidget → WidgetHelper → StandardWidget 或 AlignedWidget、ClockWidget → RemoteViews | ID 并集、每实例尺寸、背景广播、透明热点。预览只共享部分生成逻辑 |
| 迁移边界 | BackupSchema、BackupManager 和 SAF → 验证计划、确认、批量写、调度及刷新 | 文件与数据库是不同边界。禁止用 JSON 代表数据库可回退 |

I 当前只有一个 Gradle 模块。工作包是协作边界，不要求拆模块或引入额外抽象层。共享表、Manifest、生成绑定的资源名和广播身份都必须由指定整合者串行处理。

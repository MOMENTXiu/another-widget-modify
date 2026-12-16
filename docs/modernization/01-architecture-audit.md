# 架构、状态与更新路径

源码入口为 [AWApplication](../../app/src/main/java/com/tommasoberlose/anotherwidget/AWApplication.kt)、[Manifest](../../app/src/main/AndroidManifest.xml)、[MainWidget](../../app/src/main/java/com/tommasoberlose/anotherwidget/ui/widgets/MainWidget.kt)。下文描述当前工作树，风险为静态推断，实测见 [07](07-validation-report.md)。

## 生命周期与依赖方向

`AWApplication.onCreate` 在 UI、广播或服务冷启动时都执行。依次设置 Crashlytics 收集开关（非 Debug）、初始化 Kotpref、DebugLogger、AppCompat 夜间模式、Realm 默认配置，然后执行字号校正。JodaTimeAndroid 仅 import，未调用 init。Realm 初始化在任何日历开关之前，因此禁用日历也无法绕过 JNI 加载问题。

`MainActivity` 使用 ViewBinding，`activity_main` 装载外层图。`MainFragment` 内嵌选择器图，旁路进入独立的 `SettingsFragment`。Activity 级 MainViewModel 用 Kotpref LiveData 与 MediatorLiveData 聚合颜色、时钟和主体变化。子页多直接写 Preferences，独立选择器经 Activity Result 或直接写入。`fragmentScrollY`、搜索与编辑草稿属于内存。`MainActivity.onStart…onStop` 注册全偏好监听，每个键变化都可能广播全量更新，包含缓存键。界面离开后需要各生产者主动通知。MainFragment 在 resume/pause 注册和撤销 EventBus，更新请求等待 300 ms 合并。不要把预览延时误作桌面限流。

~~~mermaid
flowchart TD
  UI[设置与编辑器] --> P[Kotpref]
  P --> VM[MainViewModel] --> Preview[MainFragment]
  P -->|Activity started| U[MainWidget.updateWidget]
  Timer[广播 / Job / 用户动作] --> C[日历服务] --> DB[Realm Event]
  Timer --> L[位置服务] --> P
  Timer --> W[天气刷新] --> P
  L -->|区域变化| W
  N[通知 / 媒体 / Fit / 电池] --> P
  C --> U
  W --> U
  N --> U
  U --> IDs[两个 Provider 的 ID 并集]
  IDs --> R[逐实例取尺寸和字体]
  R --> V[Standard / Aligned]
  Preview --> V
  DB --> V
  P --> V
  V -->|View| Preview
  V -->|主体位图 / 点击热区 / ClockWidget| Host[Launcher RemoteViews]
~~~

## 桌面协议与预览

| 项 | MainWidget | WideWidget |
|---|---|---|
| 元数据 | the_widget_info | wide_widget_info，继承 MainWidget |
| 首选格数 | 4×1 | 5×1 |
| minWidth / minResizeWidth | 250 / 250 dp | 340 / 340 dp |
| minHeight / minResizeHeight | 30 / 30 dp | 30 / 30 dp |
| 允许缩放 | 横、纵 | 仅纵 |

两者均为 home_screen，共用 `the_widget` 初始/锁屏布局、静态 `widget_preview`、配置 MainActivity、86,400,000 ms 周期。格数与 dp 是宿主输入，[实际网格由 Launcher 决定](https://developer.android.com/develop/ui/views/appwidgets/layouts)。不要在 HyperOS 验证前修改宽度下限或允许宽版横向收缩。

- MainActivity 读取 EXTRA_APPWIDGET_ID。添加按钮或根层返回时，`addNewWidget` 请求全量刷新、返回 RESULT_OK 和 ID。`singleInstance` 的 onNewIntent 也处理 extras，普通打开未显式重置旧 ID，需测连续配置及进程重建。子页修改即时落盘，取消添加也无独立草稿事务。
- 系统 onUpdate 遍历收到的 ID，onAppWidgetOptionsChanged 单独重绘。应用主动更新将两组件 ID 拼接，经 IntentHelper 显式发给 MainWidget，背景点击仅带当前 ID。onEnabled 按组件回调，初始化日历、两类周期、媒体及日历 Job。onDisabled 仅在两组皆空时请求撤销事件、天气、定位闹钟，未在此取消日历 Job。开机等广播也可能在无实例时重排。
- `WidgetHelper.WidgetSizeProvider` 读取 MAX_WIDTH/MAX_HEIGHT 并乘 density。实际位图宽取实例宽减 8dp 与系统短边减 16dp 的较小值，未使用返回高度或 OPTION_APPWIDGET_SIZES。缺省 0、窄屏、横屏与折叠切换是风险点。自定义字体通过 GMS FontsContractCompat 回调，失败传 null。每次创建 HandlerThread 未见退出，旧回调也可能晚于新配置。
- 居中 `TheWidgetBinding → the_widget_sans`，左右 `LeftAlignedWidgetBinding → left/right_aligned_widget_sans`。生成普通 View 后 BitmapHelper 以 ARGB_8888 绘主体，再用 ALPHA_8 空白图对齐日期、天气、事件等点击区。ClockWidget 单独配置 TextClock、时区、颜色和间距。`view.layout` 传入编码后的 MeasureSpec，不能将其当成真实宽高。多处捕获异常后交给 CrashlyticsReceiver，有可能仅部分更新。
- 预览使用 `MainWidget.getWidgetView → generateWidgetView` 的普通 View，共用主体规则，但单独摆放时钟、背景和重力，基础高度 120/180dp，时钟额外 100dp。不会经过最终位图、PendingIntent、Launcher 尺寸或系统预算。渲染期间还会查询 Realm、更新电量、为闹钟排程，不能把此函数当纯函数。

## 日历和持久化

`CalendarHelper.updateEventList → UpdateCalendarService.enqueueWork` 无条件请求 dataSync FGS，服务内再判断开关及 READ_CALENDAR。`EventListenerJob` 1005 监听 CalendarContract.CONTENT_URI 后代并重新注册。NewCalendarEventReceiver 处理 provider 变动和翻页。UpdatesReceiver 在开机、包更新、日期时间/时区/语言变化时还清通知、读取媒体、触发日历。

`CalendarProvider` 从本地午夜查至 showUntil 上限，逐实例补全事件，排除删除、过期及被排除的日历。全天事件按本地偏移修正，也将双午夜边界视作全天。同日定时排在全天前。过滤出空集时清表及游标，否则 `EventRepository.saveEvents` 在事务中全量替换排序后的集合，选首个过滤后事件。撤权或关闭分支重置游标，未统一清表。查询错误有静默捕获，不能据空画面推断数据已删除。

唯一 RealmObject `models/Event.kt` 无显式主键。Long 为 id、eventID、startDate、endDate，Int 为 calendarID、selfAttendeeStatus、availability，String 为 title、address，Boolean 为 allDay。未设置文件名、显式 schemaVersion 或迁移器，启用 `deleteRealmIfMigrationNeeded()`。翻页和 getNextEvent 使用全局 nextEventId 匹配 eventID，重复事件多个实例可能同 ID。已有游标分支只检查时间，未重验所有过滤器。Realm 对象有线程约束，保留事务、复制和关闭边界。迁移前禁止用真实文件试开新版。

[Preferences](../../app/src/main/java/com/tommasoberlose/anotherwidget/global/Preferences.kt) 是全局 KotprefModel，默认同步提交，混用显式 PREF_* 与属性名。`BackupManager` 以 SAF 导入导出 `another-widget-backup` v1，读取上限 4 MiB。校验后用户确认，跳过缺失或无效字段，bulk 写并清预报缓存、时间戳与错误，自动模式还清经纬度。未全清区域锚点或显示快照，只直接重排天气、更新 Widget 和 EventBus。后续动作失败可能已写入偏好。Manifest 的 allowBackup=true 与手动 JSON 是两条路径，`xml/backup_descriptor.xml` 未见挂接。应单独验证[系统备份与设备迁移](https://developer.android.com/identity/data/autobackup)边界。

## 天气与定位的两条路径

| 入口 | 判断、外部 I/O 和提交 |
|---|---|
| WeatherReceiver | 开机、包更新、时间/时区/语言变化或显式设置时重排。启用则 RTC setRepeating 从当前时刻开始，按 30 分钟到 24 小时触发。GlobalScope.IO 调 WeatherHelper，缺坐标报错返回，不主动定位 |
| WeatherNetworkApi | 每次构造实例有自己的 Mutex，跨实例无串行保证。QWeatherRepository 规范化 HTTPS，v1 hourly 经纬度两位小数、24 小时、localTime，按需附包名和签名摘要。缺缓存、超 10 km、缓存不新鲜或无可用小时才请求。3 小时 TTL 不保证每 3 小时发网 |
| WeatherCache | 选已开始的最近小时，全部在未来时选最早一条，绝对偏差上限 3 小时。显示时换算单位、本地 6–18 时用日间图标，保存快照后全量更新。网络失败可复用旧预报，选不到小时只记日志，旧图标可能仍显示。展示旧值也会清错误 |
| LocationChangeReceiver | 独立 RTC 每小时，首次延后 1 小时。WeatherHelper 先启动 location FGS。LocationService 内才检查手动地址，手动模式跳过定位，若用户刷新则进入天气判断。自动模式按年龄 ≤30 分钟、精度 ≤500m 选最新已知点，同龄优先更准。主动刷新或无候选才请求 NETWORK，5 秒、≤2000m。失败只判断有无已存坐标，6 小时新鲜度函数未参与此处决策 |
| processPosition | 距锚点 ≤10 km 复用，否则 GeoAPI v2 解析稳定 ID。同区仅写坐标，首次建立锚点不强制取预报，换区进入天气判断，解析失败按预报距离或缓存缺失决定。手动刷新并不保证发网。天气开关和 JSON 恢复仅操作 WeatherReceiver，定位定时器可能与开关脱节 |

## 其他入口与边界

- NotificationListener 连接和媒体通知触发 MediaPlayerHelper 读活动会话。普通通知过滤进行中、组摘要和 SystemUI，存最后一条标题、图标、ID、包名，撤销时清理。是否采集与是否展示分离。BatteryLevelReceiver 写电量状态。BatteryListenerJob 的 schedule 指向 EventListenerJob，未发现外部调度调用，勿按活跃任务迁移。
- ActivityDetectionReceiver 用 GMS ActivityRecognition 的步行/跑步退出及 Fit 聚合。Glance 是项目自己的优先级列表。Google 服务缺失时天气定位仍可使用系统 provider，字体、Fit 和默认天气点击须独立验证。
- 普通刷新背景只重绘。设置页手动刷新还检查位置、日历、媒体并清上次通知。天气热点经 WidgetClickListenerReceiver 区分刷新与启动应用，默认指向 Google 天气，异常回退搜索。时间与日期的“刷新”返回接收器 Intent 却交给 getActivity，需分开测。
- DebugLogger 按 debugMode 开关写 Logcat 与私有 debug-logs，单线程、5 MiB 轮换，针对已登记值及敏感字段脱敏。坐标和区域仍可能在诊断文本中，导出应提醒。时区选择另用 Geocoder 与 GeoNames HTTP，和 QWeather 无关。

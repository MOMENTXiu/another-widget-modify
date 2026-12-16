# Android 17 影响评估与分阶段迁移

目标 compile 37 / target 37，建议 min 36。[工具链样例](02-dependency-audit.md) 证明版本有落点，完整应用仍在 31/30/23。开发分支可先单独编译再切 target 以隔离错误，不发布降级目标。以下按实际调用点评估从 target 30 跨至 37 的累积影响。

## 目标平台行为与风险

| 优先级与主题 | 实际证据 | 处理与放行条件 |
|---|---|---|
| P0 · 安装与配置入口 | Debug/Release 合并 Manifest 中有 filter 却缺 exported 的两个组件为 MainActivity 和 NotificationListener。配置 Activity 仅有 MAIN + LAUNCHER 启动过滤器，XML 指向它 | MainActivity 显式 true，补独立 APPWIDGET_CONFIGURE 入口并验证取消/完成结果。通知监听按官方示例 false，保留 BIND_NOTIFICATION_LISTENER_SERVICE。两 Provider 保持 false。检查第三方合并结果。[Android 12](https://developer.android.com/about/versions/12/behavior-changes-12) · [监听器](https://developer.android.com/reference/android/service/notification/NotificationListenerService) · [配置协议](https://developer.android.com/develop/ui/views/appwidgets/configuration) |
| P0 · PendingIntent | 55 处工厂调用，Standard 14、Aligned 13、Clock 1、服务 2、Receiver 18、Helper 7。仅两处背景刷新显式 immutable。其余含创建、撤销和重排 | 静态点击和定时广播优先 immutable。GMS 回填 ActivityTransitionResult 的显式广播单独验证可变性。统一创建/撤销的组件、action、requestCode、data 和可变标记。extras 不参与匹配。按尺寸连点验证旧 Intent 不串用。[Android 12](https://developer.android.com/about/versions/12/behavior-changes-12) |
| P0 · 广播与点击 | 多个系统与内部 action 共用 exported receiver，部分 Manifest 尾段 ACTION_WEATHER_UPDATE 等与 Actions.kt 的 WEATHER_UPDATE 不符。显式内部广播仍可到达。GlanceTabFragment 仅动态监听系统 NEXT_ALARM_CLOCK_CHANGED | 区分系统与内部，内部显式定向，系统独有动态广播适用例外。优先让外部页面由用户点击的 activity PendingIntent 直达，刷新用 broadcast，空操作不放空 Intent。检查天气代理、跨包和 singleInstance 复用，避免笼统授予后台拉起能力。[Android 14](https://developer.android.com/about/versions/14/behavior-changes-14) · [Android 17](https://developer.android.com/about/versions/17/behavior-changes-17) |
| P0 · 日历 FGS | CalendarHelper 先起服务，开关/权限在内部才查。UpdatesReceiver 开机也走此路。声明 dataSync 未见 FOREGROUND_SERVICE_DATA_SYNC | 优先改为调度有限的本地查询，Job 触发可重用，后台持久任务使用唯一 Work，先检查开关和 READ_CALENDAR。若保留 FGS 须匹配权限与类型，不从 boot 起 dataSync。覆盖拒绝、撤权、包更新。[服务类型](https://developer.android.com/develop/background-work/services/fgs/service-types) · [Android 15 限制](https://developer.android.com/about/versions/15/changes/foreground-service-types) |
| P0 · 位置 | Manifest 及 Dexter 请求只有 FINE，Service 记 COARSE 状态。启用天气不代表授权。定时和手动模式均可能先起 location FGS，再判断手动地址 | 在入口先判开关、模式、权限与前台条件。手动位置完全绕开定位服务。优先近似定位，确需精确时同时请求 coarse/fine。后台缺资格时用上次已知坐标更新天气并延后重新定位。WorkManager 不授予后台定位资格，不自动添加后台权限。保留自动区域检查目标，后台及时性在设备验收前标风险。[位置授权](https://developer.android.com/develop/sensors-and-location/location/permissions/runtime) · [后台启动](https://developer.android.com/develop/background-work/services/fgs/restrictions-bg-start) |
| P0 · 精确闹钟 | 源码有 7 处 setExact 与 1 处 setExactAndAllowWhileIdle，未声明精确闹钟权限。AlarmHelper 读下一闹钟也会排程。WeatherReceiver.setOneTimeUpdate 未见调用且把相对时间交给 RTC | 天气与位置原重复任务保持可延迟。普通刷新、通知过期、Fit 先考虑非精确调度，读状态时重判时间。事件若确需准点再评估用户授权、canScheduleExactAlarms 与拒绝回退，不默认申请 USE_EXACT_ALARM。[官方闹钟指南](https://developer.android.com/develop/background-work/services/alarms) |
| P0 · RemoteViews | 两渲染器每次生成主体与多个透明热区，未统计总图像预算，MainWidget 捕获异常后可能留旧画面 | target 37 超预算可能抛 IllegalArgumentException。按当前窗口估算上限 `6L × 宽px × 高px`，逐实例统计同一 RemoteViews 所有布局中的不同 Bitmap/Icon 字节。约束实际尺寸，透明命中层保留 alpha，复用相同图像，保留全量更新。用最小屏、高密度、最大字体、长事件、两 Provider 压测，失败时保留可读内容并记录。[Android 17 Widget 限制](https://developer.android.com/about/versions/17/behavior-changes-17) |
| P1 · Job 与后台存活 | EventListenerJob 同步触发服务并重新注册。WeatherReceiver、UpdatesReceiver 直接 GlobalScope.launch 后返回，两个服务 START_STICKY。WorkManager 只见依赖 | 回调快速返回，短广播工作用 goAsync 与 finally 完成，持久网络用可取消的唯一任务。分离本地时刻推进、联网 TTL、区域检查。覆盖进程死亡、Job 配额、Doze、重启及最后实例移除。[Android 16 全应用变化](https://developer.android.com/about/versions/16/behavior-changes-all) |
| P1 · 通知 | 未声明 POST_NOTIFICATIONS，两个 FGS 均有低重要性通知，音乐和第三方通知依赖系统通知访问 | 保留 FGS 时必须提供通知。发布通知的授权、启动服务资格、读取其他通知的特殊访问分开判断。拒绝发布不应关闭媒体功能。[通知权限](https://developer.android.com/develop/ui/views/notifications/notification-permission) |
| P1 · 窗口与返回 | 主题 fitsSystemWindows + 状态栏色，12 Activity 声明 portrait。MainActivity 返回负责子图和添加，CustomDate、MediaInfoFormat 返回提交 | target 36 起在 Android 16 不能靠旧退出开关规避 edge-to-edge。API 37 大屏 ≥600dp 不能依赖锁方向。对标题、滚动区、底部添加、面板和编辑器分配系统栏/IME Insets，避免重复 padding。用 AndroidX OnBackPressedDispatcher，区分取消预测手势和完成提交。[Android 16](https://developer.android.com/about/versions/16/behavior-changes-16) · [Android 17](https://developer.android.com/about/versions/17/behavior-changes-17) |
| P1 · 存储与网络 | READ_EXTERNAL_STORAGE 配 WallpaperManager.drawable，SAF 用于 JSON 和文本。usesCleartextTraffic=true，GeoNames HTTP，QWeather HTTPS | 移除无效读存储申请，保留预览意愿、窗口壁纸或纯色后备，不申请全盘权限。验证 GeoNames 安全端点再收紧全局明文配置。target 37 默认 CT，测试用户 API 主机证书和错误反馈。外部浏览器链接与应用网络分开。[WallpaperManager](https://developer.android.com/reference/android/app/WallpaperManager) · [17 全应用变化](https://developer.android.com/about/versions/17/behavior-changes-all) |

未发现短信、联系人提供器、蓝牙套接字或应用自有播放器。CalendarContract 与 Contacts Provider 不同，无需为本次升级新增联系人、短信、蓝牙或录音权限。

## 遗留缺陷单独立项

- `UpdatesReceiver.setEventUpdate` 比较 epoch startDate 与时长 limit，正常当代时间会落入 else。另有 ±30 毫秒分支。撤销时缺 ACTION_TIME_UPDATE。NotificationListener 以 28943 撤销却以 5 创建。先用固定时钟测试开始、结束、重复、切换时区和连续通知，再单独改行为。
- `AWApplication.calibrateVersions` 每次启动均写回，用户可选的大字号也受影响。先用历史偏好、空数据和备份恢复分别断言。不要靠改默认值覆盖用户选择。字体 0、时钟 12–18、下载字体 query 与备份校验不一致，需独立往返测试。
- 定位排程不同步、同区手动刷新未必取预报、初次定位后天气可能等下一周期、跨实例 Mutex 与迟到响应，日历撤权后旧缓存、Fit 条件运算优先级、问候夜间空值均是既有风险。先记录旧行为，再按意图分别修复，避免藏入外观提交。

## 实施顺序与回退

| 阶段与建议提交边界 | 输出与验收 | 失败处理 |
|---|---|---|
| 0 · docs | 本目录，保护现有差异。旧 Debug、测试、Lint、原生库和样例记录见 [07](07-validation-report.md) | 保留已有修改 |
| 1a · fix/release-resources | 核查 9 个仅有翻译的键与夜间资源的所有引用和语义，恢复合适默认资源或单独处理已证实无用项。重跑旧 Release，禁止 lint 降级 | 只回退资源提交 |
| 1b · chore/android17-toolchain | Wrapper、JDK、AGP、namespace、内置 Kotlin、Binding、插件适配分步验证。老 Realm 插件与 AGP 不可盲升，先用样例作兼容验证。若 RS DSL 阻塞，前置已验证的支持开关移除，单独提交 | 保留旧 31 基线作为对照，禁止将其冒充目标产物 |
| 1c · 数据门槛与依赖 | **在接触旧库前确认文件升级方案**。若需 Realm 同步升级才能编译，独立提交插件及 SDK，禁止删库兜底。用旧版构建合成含重复、全天及多日的文件，关闭连接留副本。比较模型字段、行数、内容、游标、偏好及两个绑定，验证首次和二次打开 | 失败停止写入，保留原库。旧版本配原始快照回退，勿用旧 SDK 打开已升级库。若需要 Room 另提方案 |
| 1d · fix/platform-behavior | 先 Manifest/Intent，再后台与权限、窗口与返回，分开提交。最后 target 37，单独评估 min 36。两系统启动、授权、添加和刷新通过才称可运行 | 不以 API 降级或全局 opt-out 放行 |
| 2 · fix/16kb-page-size | RS 支持包、阴影重写、打包和 Realm 验收独立。正式产物运行 [03](03-native-compatibility.md) 的检查及 4/16 KB 读写回归 | 任一静态或运行门槛未过则不发布 |
| 3 · 设计确认 | 评审 [04](04-ui-semantic-inventory.md) 与 [05](05-ui-design-proposal.md)，核对页面线框、共享作用域和交互 | 未确认不改信息架构、UI 框架或桌面架构 |
| 4 · 逐页实现 | 预览及天气 → 日历和时钟 → 第二行 → 外观、手势 → 应用设置。每页独立测试和提交 | 保留原键与返回契约，可逐页退回 |
| 5 · 集成 | 同签名高版本覆盖安装，归档校验值、设备矩阵、签名 Release、Lint 和测试证据 | 不卸载清数据来模拟升级，不用样例或旧 APK 交付 |

没有现成 CI。后续采用同一组本地/CI 命令验证 assembleDebug、testDebugUnitTest、lintDebug、assembleRelease、合并 Manifest、原生对齐。仪器测试分离到明确的设备矩阵。兼容代码先查业务用途再删，尤其 ISO 偏移解析、定位 fallback、权限恢复和字体选择，不能用 minSdk 批量裁剪。

# 页面与设置语义清单

## 阅读规则

依据 [Preferences.kt](../../app/src/main/java/com/tommasoberlose/anotherwidget/global/Preferences.kt)、[BackupSchema.kt](../../app/src/main/java/com/tommasoberlose/anotherwidget/helpers/BackupSchema.kt)、[设置页](../../app/src/main/java/com/tommasoberlose/anotherwidget/ui/fragments/tabs)、[渲染器](../../app/src/main/java/com/tommasoberlose/anotherwidget/ui/widgets) 和下列消费者。前半按一次用户选择分组，末尾按属性逐个列出默认值、类型、持久化键和备份范围。颜色与透明度、应用名与包名分别落盘。117 个属性不等于 117 个开关。

所有列出的属性都在全局 Kotpref / SharedPreferences。仅在描述中标明应用专用、运行快照或历史字段时区别用途。桌面配置对两种尺寸全部生效，按 ID 的是宿主尺寸与绑定。除注明外，行在对应页面可见可编辑，无额外权限或专门后台任务。MainActivity started 时任意偏好写入都可能触发两种尺寸重绘。普通单选即写，BottomSheetMenu 多选逐次回调。明确提到的“建议”均未实施。

## 页面与入口地图

- `nav_graph` 的 MainActivity → MainFragment 包含预览和子图 `settings_nav_graph`。默认 PreferencesFragment 依 XML 顺序为字体、布局、时钟、日历、天气、Glance、手势。行进详情，时钟、日历、天气右侧开关独立。三个详情的 XML alpha 条件均为 1/1，关掉功能仍可预设。齿轮从主层进入外部 SettingsFragment，子页顶栏替换为返回。
- TypographyFragment → CustomDateActivity、CustomFontActivity。ClockFragment → TimeZoneSelectorActivity。WeatherFragment → BottomSheetQWeatherSettings、CustomLocationActivity、IconPackSelector。CalendarFragment → 分账户多选。LayoutFragment 与其他外观页共用 BottomSheetColorPicker。GesturesFragment → ChooseApplicationActivity。
- GlanceTabFragment → CustomNotesDialog 或 GlanceSettingsDialog → MusicPlayersFilterActivity、AppNotificationsFilterActivity、MediaInfoFormatActivity、系统授权和 Fit 登录。App 列表筛选与内容顺序独立。
- SettingsFragment → BackupRestoreActivity、SupportDevActivity、调试文件选择、翻译/反馈/隐私链接。IntegrationsActivity 已声明，但入口和网站行在 fragment_app_settings.xml 中 gone，列表只注册适配器。没有证据支持新增集成中心。共 12 个 Activity、10 个 Fragment，两个图。ViewPagerAdapter 不是当前导航入口。

## 应用、预览与维护

| 属性或操作 | 当前交互与生效条件 | 行为、依赖和副作用 | 建议 |
|---|---|---|---|
| darkThemePreference | 设置单选，跟随/浅/深 | AWApplication 与 SettingsFragment 设置 AppCompat，可能重建。颜色编辑按当前 Activity 模式，宿主渲染按 Context.uiMode，强制主题须交叉测 | 显示当前模式，保留历史值 |
| showPreview | 设置开关 | MainFragment 使主体预览可见，非桌面总开关。高度公式另加时钟 100dp，关闭预览且开启时钟需测 | 就地折叠 |
| showWallpaper | 设置开关，启动时也检查 READ_EXTERNAL_STORAGE | 仅预览背景。旧请求回调可能写 false。getCurrentWallpaper 异常回 null | 保留意愿，说明不可用并回退纯色 |
| showXiaomiWarning | Xiaomi 且为真才弹 | “忽略”和进入系统详情都会写 false，不代表已获授权 | 一次性提示，与权限分开 |
| debugMode | 设置开关，整数 0/1 | DebugLogger 记录日志、坐标等，关闭不清旧文件，独立于 Crashlytics。未纳入 JSON | 高级开关与隐私说明 |
| 导出/清空调试 | 独立按钮 | SAF 写文本。清空直接删轮转文件，若仍开启可继续产生日志 | 保留导出，清空需确认 |
| 立即刷新 | 设置按钮，动画结束后触发 | 尝试启动定位、日历、媒体，清最后通知。任一步异常可能跳过余项。与点击背景重绘不同 | 各来源给出可观察的结果 |
| 添加与返回 | 只有有效配置 ID 显示添加 | 添加与选择器根返回可完成绑定，普通根返回直接退出。所有页面共享已落盘设置 | 显示当前尺寸及影响全部的说明 |
| 备份、恢复 | SAF 创建/打开文档，校验后显示日期、版本、确认 | 导出最多 83 项，自动位置时 81。恢复部分合并并清部分缓存，见 [01](01-architecture-audit.md)。无存储权限要求 | 预列有效/跳过数、坐标及缺失 Key，保留取消 |
| 支持、链接 | 商品列表与外链 | SupportDevViewModel 查询 5 个捐赠 SKU，购买后确认及消耗。Activity 仅映射 4 个标题。依赖商店、包名及账号。反馈、翻译与隐私仍指向上游 | 保留入口，区分不可用、取消与成功。不自动发起购买 |

## 外观与时钟

下表每个颜色目标均含普通与 Dark 两组独立值。BottomSheetColorPicker 使用色板、可用时粘贴、复制、透明度百分比，回写两位十六进制 alpha 有 150 ms 延迟。选择器仅编辑当前模式。建议标注正在编辑的模式，保留透明值与复制能力，拖动中本地预览，落盘时保证末值。ColorHelper 读取失败与透明不可混淆。

| 属性 | 当前控件与条件 | 消费者和影响 | 建议 |
|---|---|---|---|
| widgetAlign | Layout 单选 0 左、1 右、2 中 | 切换 Standard/Aligned 渲染、热区、预览高度及翻页方向能力，和 4×1/5×1 无关 | 三个有文字的示意选项 |
| showDividers | Layout 开关 | 两渲染器分隔符及末端间距，内容不存在时不可见 | 即时预览开关 |
| secondRowTopMargin | Layout 无/小/中/大 | 事件或 Glance 副行上距，四档 0–3 | 离散选项，注明出现条件 |
| clockBottomMargin | Layout 同四档 | ClockWidget 在 showClock 时选对应间隔 View | 与时钟联动提示 |
| backgroundCardColor / Alpha | Layout 色板 | 主体背景 RGB 与 alpha，默认黑色全透明 | 棋盘透明预览 |
| textGlobalColor / Alpha | Typography 色板 | 正文、日期、主行图标着色 | 主行色样 |
| textSecondaryColor / Alpha | Typography 色板 | 副行文字、图标 | 副行色样 |
| clockTextColor / Alpha | Clock 色板 | 主时钟和附加时区 | 时钟色样 |
| textMainSize | Typography 数字列表 10–40sp | 主行文字及天气、箭头缩放。启动时大于 36 变 32 | 步进 1 与数值输入，先处理启动校正 |
| textSecondSize | 同上 | 副行文字、图标、分隔符。启动时大于 28 变 24 | 同上，验证重启 |
| textShadow / textShadowDark | Typography 分模式三选 | 0 关、1/2 两档。文字与图标路径不同。见 [03](03-native-compatibility.md) | 带阴影样例的离散单选 |
| customFont、customFontName、customFontFile、customFontVariant | Typography 列表，系统 0、内置 1、下载 2、搜索动作 3。当前内置或已有 query 才列对应项 | CustomFontActivity 选择字族/字重，File 实为 GMS 查询串。内置读 assets，下载依赖目录 Google Key 和 Fonts 服务。切系统会清三项。BackupSchema 仅接受 1–3 且不带 query，系统 0 或下载字体恢复可能失真 | 区分搜索、已选、失败回退，保留原查询 |
| dateFormat | Typography 默认/已有/自定义 | CustomDateActivity 示例草稿默认 EEEE, MMM dd，返回写入。DateHelper 按 Locale 格式化，非法回退。空用星期与无年份缩略日期 | 模式输入和真实日期预览，保留返回提交 |
| isDateCapitalize、isDateUppercase | 自定义日期页一个循环按钮 | 原样/按空格首字母/全大写，全大写优先。选回默认日期会将两者置 false | 三选一，映射回两个布尔值 |
| showClock | 首页开关 | 控制时钟、附加时区及间距，关闭保留下级配置 | 保留直接开关 |
| clockTextSize | Clock 单选 12–46 偶数 | 声明 90，进程启动大于 50 写 32。ClockWidget 先 toPixel 再 SP。备份验证下限 20，12–18 可选却不能恢复 | 离散步进 2，实测密度与字体缩放 |
| showAMPMIndicator | Clock 开关，24 小时制隐藏行 | 影响主时钟 AM/PM，切制式不应擦除偏好 | 随制式显示 |
| altTimezoneId、altTimezoneLabel | 搜索地点或清空 | TimeZoneSelectorActivity 调 GeoNames。ID 与标签都非空且时钟开启才显示。清空成对写入。与天气位置无关 | 独立选择器，失败保留旧值 |

## 日历与事件

需要 READ_CALENDAR 才能读取及在桌面显示。CalendarHelper.applyFilters 和 EventRepository 同时影响日历与 Glance。筛选不修改系统日历。

| 属性 | 当前 UI 与条件 | 行为、影响和例外 | 建议 |
|---|---|---|---|
| showEvents | 首页开关 | 授权后读取并由观察者管理 Job 1005。拒绝或 MainActivity 恢复发现撤权时写 false | 同行显示授权状态和开关 |
| calendarFilter | 账户分组多选，空列表提示 | 选中表示显示，实际存未选 ID 的逗号串，空表示不排除。写后有权限则重查。跨设备 ID 不一定相同 | 保留正向勾选，迁移核对排除语义 |
| calendarAllDay | 日历开关 | false 排除全天，显式重绘，无直接重查，旧游标可能继续命中 | 预览全天样例 |
| showDeclinedEvents / showInvitedEvents / showAcceptedEvents | 同一多选，分别对应拒绝、受邀、接受 | 三个独立布尔，每次变更触发有权限重查。全不选仍可能保留 NONE 或 tentative | 复选组，勿改为单选 |
| showOnlyBusyEvents | 日历开关 | 仅排除 FREE，非严格只接受 BUSY。重绘而非直接重查 | 文案“隐藏空闲事件” |
| showUntil | 日历单选 | 6/7/0/1/2/3/4/5 对应 30分/1时/3时/6时/12时/1天/3天/7天。影响查询、游标、调度，触发重查 | 按时长排序，保留原编码 |
| showNextEventOnMultipleLines | 日历开关 | 专属事件允许多行，影响长标题、倒计时和高度 | 长标题预览 |
| showDiffTime | 日历开关 | 未来事件相对时间，也影响 Glance 事件 | 在事件样例中显示 |
| widgetUpdateFrequency | 日历单选，仅 showEvents 且 showDiffTime 可点。透明度表达式与点击条件不同 | 低/默认/高影响相对时间文案和事件排程意图。短时刻度约为“即将”/15分/5分。调度存在时间基准问题，详见 06 | 明确是事件倒计时精度 |
| secondRowInformation | 日历 0 时间、1 地址 | 地址存在时显示并点开地图，否则回退时间，时间点击强制详情 | 显示回退说明 |
| showNextEvent | 手势页开关 | 多于一项才有翻页，居中有前后，左右版仅下一项。切换全局 nextEventId | 放到事件行为组，保留差异 |
| openEventDetails | 手势页二选一 | 主事件点击进详情或日历，强制详情热点另算 | 与事件热点一起预览 |

## 天气、凭据与位置

| 属性或动作 | 界面条件 | 实际效果 | 建议 |
|---|---|---|---|
| showWeather | 首页开关 | 设/撤 WeatherReceiver，未同步设/撤 LocationChangeReceiver。需 icon 非空才渲染，错误分预报与定位两类 | 显示缺失条件，关时保留配置 |
| weatherRefreshPeriod | 天气页单选 0–5 | 对应 30分、1/3/6/12/24时的检查间隔。观察者通过 checkLocationPermission 在有 FINE 时重排，手动免权限路径需测即时生效 | 标“检查天气间隔”，区分联网 TTL |
| weatherTempUnit | C/F 单选 | US、LR、MM、GB 默认 F，其余 C。变化时启动刷新再写偏好，画面读 weatherRealTempUnit。需验证旧值竞态 | 单选，核对缓存换算与符号 |
| weatherIconPack | IconPackSelector 四组 | 0 默认、1 简约、2 Cool、3 Google News，仅映射当前条件码。默认会随明暗变化 | 保留图例单选 |
| weatherProviderQWeatherHost | QWeather 弹层编辑 | 空回退 devapi.qweather.com，HTTPS。保存可复用旧缓存，主机变更不保证立即请求 | 显示当前主机及验证状态 |
| weatherProviderApiQWeather | 同层 Key 输入 | 保存到全局偏好，不进手动 JSON。空缺时更新可能移除显示值。与 Google 字体 Key 无关 | 遮蔽、禁止回显至摘要和日志 |
| weatherProviderQWeatherAndroidRestriction | 同层开关 | 为受限制凭据附加包名与签名信息，不改变系统授权 | 放在凭据下，提示 debug/release 签名差异 |
| 测试 / 保存 / 控制台 | 使用输入草稿，测试中只禁测试按钮 | 测试用当前坐标或参考点发真实请求，不写配置。保存 trim 后写三项并请求天气判断。关闭取消测试协程 | 明确区分“测试连接”和“保存”，提示可能消耗配额 |
| customLocationAdd、customLocationLat、customLocationLon | CustomLocationActivity 搜索地址或选自动，自动切换要求 FINE。天气开启且地址空又缺权限时显示提示 | 地址非空代表手动，Geocoder 结果连坐标写入。自动授权后移除三键，Lat/Lon 改作缓存。只有手动坐标进 JSON。手动无需位置采样，但当前定位服务在判断前已启动 | 两种模式分开，标明坐标随备份导出 |

## Glance 与操作目标

GlanceTabFragment 的列表行进入配置，变暗行仍可点。除备注直接编辑，其余由 GlanceSettingsDialog 处理，开关有 300 ms 延时。主事件有优先权。没有专属事件时按顺序显示首个可用候选，点击命中另有一遍判断。结果可能与开关选中状态不同。

| 属性 | 当前条件与交互 | 消费、后台与风险 | 建议 |
|---|---|---|---|
| enabledGlanceProviderOrder | 拖动结束写逗号分隔 ID | 已存顺序后补未列项，不表示启用。默认音乐、闹钟、电量、备注、步数、通知、问候、事件。未安装 Fit 时会过滤 | 拖动与无障碍上下移，另列状态 |
| showMusic | 音乐开关 | 要通知访问、标题非空。MediaPlayerHelper 读活动媒体会话，点击启动播放器 | 显示授权与无播放两类原因 |
| musicPlayersFilter | 音乐详情多选、清空 | 空允许全部，否则按包名 contains。子串匹配可能误选，变更需等会话重读 | 保留空集语义，列选中数 |
| mediaInfoFormat | 音乐详情示例编辑 | %TITLE、%ARTIST、%ALBUM 与换行替换，返回时写。空或默认且无艺人时用标题 | 示例与返回保存 |
| showNextAlarm | 闹钟开关及设置方提示 | AlarmHelper 仅显示距今大于 5 分钟的系统 nextAlarmClock。读取有排程副作用 | 分开“开启”和“暂无可显示闹钟” |
| showBatteryCharging | 电量开关 | 充电优先，100% 显示已充满，否则未充且 ≤15% 才低电。候选预判中低电分支未受开关完全约束 | 一个开关解释两种状态 |
| customNotes | 独立备注弹层、确定写入 | 非空即候选，清空相当于关闭，内容进备份。优先级过高可能挡住其他内容 | 保留空值关闭与优先级提示 |
| showDailySteps | 仅安装 Fit 出现 | 依赖 Google 登录、Fit 授权、ACTIVITY_RECOGNITION，注册/撤销围栏，步数 >0 才显示。失败可写 false | 分列连接、权限与实际数值 |
| showNotifications | 通知开关 | 需通知访问才能接收。渲染检查最后 ID、标题、图标和包名。关闭显示未停止监听器更新 | 显示访问状态，说明桌面隐私 |
| appNotificationsFilter | 通知详情多选与清空 | 空全选，非空包名子串判断。影响后续消息，非历史清理 | 标明范围与清空效果 |
| hideNotificationAfter | 通知详情单选 0–5 | 30秒、1/5/10/15分、随通知移除。排程与撤销 requestCode 不同可能提前清空 | 单选并测连续通知 |
| showGreetings | 开关 | 排每日 5/9/19/22 点。早 5–8、晚 19–21 有随机文案，夜间条件 ≥22 且 <5 不可达 | 暂按现有时段描述，夜间修复另测 |
| showEventsAsGlanceProvider | 事件行，缺日历或授权显示异常 | 为真时释放专属事件区，事件作为候选参加排序，仍需 showEvents、权限及可用事件 | 明确“按优先级显示事件” |
| calendarAppName / Package | 手势 → 应用单选 | Name 为摘要，Package 决定日期/日历及部分事件路由。默认打开当前时间的日历 URI | 展示点按位置与目标 |
| weatherAppName / Package | 同上 | 默认 Google 天气，天气代理广播分流。空 Intent 抛错后可能转为网页搜索 | 测无操作、无 GMS 与刷新 |
| clockAppName / Package | 同上 | 默认系统闹钟，主时钟与附加时区同目标 | 保留共享关系 |
| eventAppName / Package | 历史返回分支与备份仍在 | 未发现独立选择入口。IntentHelper 用 openEventDetails 和 calendarAppPackage。不可推断有独立事件应用设置 | 保留数据，不展示虚构入口 |

三个应用选择器共用 ChooseApplicationActivity，枚举 MAIN/LAUNCHER。空串为默认，DO_NOTHING 和 REFRESH_WIDGET 是动作哨兵，其余为包名。切换不会改变 QWeather、日历或系统时钟来源。卸载目标、默认应用未选择和广播/Activity 类型不匹配要独立验证。

## 非交互字段

| 家族 | 写入与寿命 |
|---|---|
| weatherForecastCache、weatherForecastTime、weatherTemp、weatherIcon、weatherRealTempUnit | 预报序列及已显示快照，显示时间与请求时间不同 |
| weatherProviderError、weatherProviderLocationError | 错误提示，预报 “-” 为状态哨兵，空串无提示 |
| lastLocationTimestamp、weatherRegionId/Name/Lat/Lon | 自动缓存时间和 GeoAPI 区域锚点，Name 仅描述 |
| nextEventId、其余 nextEvent* | 全局游标与旧摘要键，实际详情从 Event 查。reset 会删除摘要 |
| isBatteryLevelLow、isCharging、googleFitSteps | 电量与 Fit 快照 |
| lastNotificationId/Title/Icon/Package、mediaPlayerTitle/Album/Artist/Package | 监听与会话快照，保存在偏好但不进 JSON |
| installedIntegrations | 历史计数，仅发现隐藏页摘要观察，无活跃配置入口 |

## 逐键核对表

行号对应 global/Preferences.kt。未显式指定 SharedPreferences 键的用属性名，JSON 使用属性名。空串写为 ""，默认列显示声明值或枚举解析值，启动覆盖见上文。末列为源码引用示例，排除 BackupSchema 与 MainViewModel。

| 行 | 属性 | 键 | 类型与默认值 | JSON | 引用位置 |
|---:|---|---|---|---|---|
| 13 | `darkThemePreference` | 同名 | int · `-1` | 是 | AWApplication:30、SettingsFragment:198 |
| 16 | `showEvents` | PREF_SHOW_EVENTS | boolean · `false` | 是 | GlanceSettingsDialog:246、StandardWidget:163 |
| 17 | `showWeather` | PREF_SHOW_WEATHER | boolean · `false` | 是 | WeatherNetworkApi:58、StandardWidget:100 |
| 18 | `weatherIcon` | PREF_WEATHER_ICON | string · `""` | 否 | WeatherHelper:69、StandardWidget:100 |
| 19 | `weatherTemp` | PREF_WEATHER_TEMP | float · `0f` | 否 | WeatherHelper:67、StandardWidget:452 |
| 20 | `weatherTempUnit` | PREF_WEATHER_TEMP_UNIT | string · `按地区 C/F` | 是 | WeatherNetworkApi:174、WeatherFragment:183 |
| 21 | `weatherRealTempUnit` | PREF_WEATHER_REAL_TEMP_UNIT | string · `按地区 C/F` | 否 | WeatherHelper:68、StandardWidget:453 |
| 22 | `calendarAllDay` | PREF_CALENDAR_ALL_DAY | boolean · `true` | 是 | CalendarHelper:66、CalendarFragment:63 |
| 23 | `calendarFilter` | PREF_CALENDAR_FILTER | string · `""` | 是 | CalendarHelper:44 |
| 25 | `nextEventId` | PREF_NEXT_EVENT_ID | long · `-1` | 否 | EventRepository:36 |
| 26 | `nextEventName` | PREF_NEXT_EVENT_NAME | string · `""` | 否 | EventRepository:37 |
| 27 | `nextEventStartDate` | PREF_NEXT_EVENT_START_DATE | long · `0` | 否 | EventRepository:38 |
| 28 | `nextEventAllDay` | PREF_NEXT_EVENT_ALL_DAY | boolean · `false` | 否 | EventRepository:39 |
| 29 | `nextEventLocation` | PREF_NEXT_EVENT_LOCATION | string · `""` | 否 | EventRepository:40 |
| 30 | `nextEventEndDate` | PREF_NEXT_EVENT_END_DATE | long · `0` | 否 | EventRepository:41 |
| 31 | `nextEventCalendarId` | PREF_NEXT_EVENT_CALENDAR_ID | int · `0` | 否 | EventRepository:42 |
| 32 | `customLocationLat` | PREF_CUSTOM_LOCATION_LAT | string · `""` | 仅手动 | BackupManager:207、CustomLocationActivity:62 |
| 33 | `customLocationLon` | PREF_CUSTOM_LOCATION_LON | string · `""` | 仅手动 | BackupManager:208、CustomLocationActivity:63 |
| 34 | `customLocationAdd` | PREF_CUSTOM_LOCATION_ADD | string · `""` | 是 | BackupManager:74、CustomLocationViewModel:16 |
| 35 | `lastLocationTimestamp` | PREF_LAST_LOCATION_TIMESTAMP | long · `0L` | 否 | BackupManager:203、LocationHelper:19 |
| 36 | `dateFormat` | 同名 | string · `""` | 是 | DateHelper:13、CustomDateViewModel:10 |
| 37 | `isDateCapitalize` | 同名 | boolean · `true` | 是 | DateHelper:21、CustomDateViewModel:11 |
| 38 | `isDateUppercase` | 同名 | boolean · `false` | 是 | DateHelper:20、CustomDateViewModel:12 |
| 39 | `weatherRefreshPeriod` | PREF_WEATHER_REFRESH_PERIOD | int · `1` | 是 | WeatherReceiver:50、WeatherFragment:199 |
| 40 | `showUntil` | PREF_SHOW_UNTIL | int · `1` | 是 | EventRepository:55、CalendarFragment:272 |
| 41 | `calendarAppName` | PREF_CALENDAR_APP_NAME | string · `""` | 是 | GesturesFragment:214 |
| 42 | `calendarAppPackage` | PREF_CALENDAR_APP_PACKAGE | string · `""` | 是 | IntentHelper:100、GesturesFragment:177 |
| 43 | `weatherAppName` | PREF_WEATHER_APP_NAME | string · `""` | 是 | GesturesFragment:226 |
| 44 | `weatherAppPackage` | PREF_WEATHER_APP_PACKAGE | string · `""` | 是 | IntentHelper:64、GesturesFragment:193 |
| 45 | `weatherProviderApiQWeather` | PREF_WEATHER_PROVIDER_API_QWEATHER | string · `""` | 否 | BottomSheetQWeatherSettings:34、QWeatherRepository:24 |
| 46 | `weatherProviderQWeatherHost` | PREF_WEATHER_PROVIDER_QWEATHER_HOST | string · `""` | 是 | BottomSheetQWeatherSettings:35、WeatherFragment:149 |
| 47 | `weatherProviderQWeatherAndroidRestriction` | PREF_WEATHER_PROVIDER_QWEATHER_ANDROID_RESTRICTION | boolean · `false` | 是 | BottomSheetQWeatherSettings:36、QWeatherRepository:53 |
| 48 | `debugMode` | PREF_DEBUG_MODE | int · `0` | 否 | DebugLogger:44、SettingsFragment:170 |
| 49 | `weatherForecastCache` | PREF_WEATHER_FORECAST_CACHE | string · `""` | 否 | BackupManager:202、WeatherCache:41 |
| 50 | `weatherForecastTime` | PREF_WEATHER_FORECAST_TIME | long · `0L` | 否 | WeatherNetworkApi:344、MainWidget:101 |
| 54 | `weatherRegionId` | PREF_WEATHER_REGION_ID | string · `""` | 否 | WeatherRegionStore:21 |
| 55 | `weatherRegionName` | PREF_WEATHER_REGION_NAME | string · `""` | 否 | WeatherRegionStore:25 |
| 56 | `weatherRegionLat` | PREF_WEATHER_REGION_LAT | string · `""` | 否 | WeatherRegionStore:22 |
| 57 | `weatherRegionLon` | PREF_WEATHER_REGION_LON | string · `""` | 否 | WeatherRegionStore:23 |
| 58 | `weatherProviderError` | 同名 | string · `""` | 否 | BackupManager:204、WeatherFragment:156 |
| 59 | `weatherProviderLocationError` | 同名 | string · `""` | 否 | BackupManager:205、WeatherFragment:159 |
| 60 | `eventAppName` | PREF_EVENT_APP_NAME | string · `""` | 是 | GesturesFragment:220 |
| 61 | `eventAppPackage` | PREF_EVENT_APP_PACKAGE | string · `""` | 是 | GesturesFragment:221 |
| 62 | `openEventDetails` | 同名 | boolean · `true` | 是 | IntentHelper:127、GesturesFragment:166 |
| 64 | `widgetUpdateFrequency` | 同名 | int · `1` | 是 | SettingsStringHelper:99、CalendarFragment:251 |
| 66 | `textGlobalColor` | PREF_TEXT_COLOR | string · `"#FFFFFF"` | 是 | ColorHelper:22、TypographyFragment:204 |
| 67 | `textGlobalAlpha` | 同名 | string · `"FF"` | 是 | ColorHelper:21、StandardWidget:801 |
| 69 | `textSecondaryColor` | 同名 | string · `"#FFFFFF"` | 是 | ColorHelper:49、TypographyFragment:230 |
| 70 | `textSecondaryAlpha` | 同名 | string · `"FF"` | 是 | ColorHelper:48、StandardWidget:817 |
| 72 | `backgroundCardColor` | 同名 | string · `"#000000"` | 是 | ColorHelper:103、LayoutFragment:235 |
| 73 | `backgroundCardAlpha` | 同名 | string · `"00"` | 是 | ColorHelper:102、LayoutFragment:240 |
| 75 | `clockTextColor` | 同名 | string · `"#FFFFFF"` | 是 | ColorHelper:76、ClockFragment:182 |
| 76 | `clockTextAlpha` | 同名 | string · `"FF"` | 是 | ColorHelper:75、ClockFragment:123 |
| 78 | `textGlobalColorDark` | 同名 | string · `"#FFFFFF"` | 是 | ColorHelper:22、TypographyFragment:202 |
| 79 | `textGlobalAlphaDark` | 同名 | string · `"FF"` | 是 | ColorHelper:21、StandardWidget:800 |
| 81 | `textSecondaryColorDark` | 同名 | string · `"#FFFFFF"` | 是 | ColorHelper:49、TypographyFragment:227 |
| 82 | `textSecondaryAlphaDark` | 同名 | string · `"FF"` | 是 | ColorHelper:48、StandardWidget:816 |
| 84 | `backgroundCardColorDark` | 同名 | string · `"#000000"` | 是 | ColorHelper:103、LayoutFragment:232 |
| 85 | `backgroundCardAlphaDark` | 同名 | string · `"00"` | 是 | ColorHelper:102、LayoutFragment:240 |
| 87 | `clockTextColorDark` | 同名 | string · `"#FFFFFF"` | 是 | ColorHelper:76、ClockFragment:179 |
| 88 | `clockTextAlphaDark` | 同名 | string · `"FF"` | 是 | ColorHelper:75、ClockFragment:134 |
| 91 | `showAMPMIndicator` | 同名 | boolean · `true` | 是 | MainFragment:254、ClockWidget:51 |
| 93 | `weatherIconPack` | 同名 | int · `0` | 是 | IconPackSelector:31、StandardWidget:788 |
| 96 | `altTimezoneLabel` | 同名 | string · `""` | 是 | TimeZoneSelectorActivity:59、ClockWidget:72 |
| 97 | `altTimezoneId` | 同名 | string · `""` | 是 | TimeZoneSelectorActivity:58、ClockWidget:72 |
| 100 | `textMainSize` | PREF_TEXT_MAIN_SIZE | float · `26f` | 是 | AWApplication:48、StandardWidget:823 |
| 101 | `textSecondSize` | PREF_TEXT_SECOND_SIZE | float · `18f` | 是 | AWApplication:52、StandardWidget:828 |
| 102 | `clockTextSize` | PREF_TEXT_CLOCK_SIZE | float · `90f` | 是 | AWApplication:44、ClockWidget:35 |
| 103 | `clockBottomMargin` | 同名 | int · `2` | 是 | MainFragment:284、ClockWidget:55 |
| 104 | `secondRowTopMargin` | 同名 | int · `0` | 是 | LayoutFragment:154、StandardWidget:152 |
| 105 | `showClock` | PREF_SHOW_CLOCK | boolean · `false` | 是 | MainFragment:105、ClockWidget:21 |
| 106 | `clockAppName` | PREF_CLOCK_APP_NAME | string · `""` | 是 | GesturesFragment:232 |
| 107 | `clockAppPackage` | PREF_CLOCK_APP_PACKAGE | string · `""` | 是 | IntentHelper:188、GesturesFragment:184 |
| 108 | `textShadow` | PREF_TEXT_SHADOW | int · `1` | 是 | ImageHelper:16、StandardWidget:854 |
| 109 | `textShadowDark` | 同名 | int · `1` | 是 | ImageHelper:16、StandardWidget:854 |
| 110 | `showDiffTime` | PREF_SHOW_DIFF_TIME | boolean · `true` | 是 | CalendarFragment:65、StandardWidget:222 |
| 111 | `showDeclinedEvents` | PREF_SHOW_DECLINED_EVENTS | boolean · `false` | 是 | CalendarHelper:63、CalendarFragment:190 |
| 112 | `showInvitedEvents` | 同名 | boolean · `false` | 是 | CalendarHelper:65、CalendarFragment:193 |
| 113 | `showAcceptedEvents` | 同名 | boolean · `true` | 是 | CalendarHelper:64、CalendarFragment:196 |
| 114 | `showOnlyBusyEvents` | 同名 | boolean · `false` | 是 | CalendarHelper:67、CalendarFragment:64 |
| 115 | `secondRowInformation` | PREF_SECOND_ROW_INFORMATION | int · `0` | 是 | CalendarFragment:262、StandardWidget:244 |
| 116 | `customFont` | PREF_CUSTOM_FONT | int · `1` | 是 | CustomFontActivity:224、StandardWidget:921 |
| 117 | `customFontFile` | 同名 | string · `""` | 否 | WidgetHelper:58、TypographyFragment:269 |
| 118 | `customFontName` | 同名 | string · `""` | 是 | SettingsStringHelper:60、TypographyFragment:283 |
| 119 | `customFontVariant` | 同名 | string · `"regular"` | 是 | SettingsStringHelper:59、StandardWidget:922 |
| 120 | `showNextEvent` | PREF_SHOW_NEXT_EVENT | boolean · `true` | 是 | GesturesFragment:78、StandardWidget:164 |
| 121 | `showNextEventOnMultipleLines` | 同名 | boolean · `false` | 是 | CalendarFragment:66、StandardWidget:234 |
| 123 | `showDividers` | 同名 | boolean · `true` | 是 | LayoutFragment:68、StandardWidget:960 |
| 125 | `widgetAlign` | 同名 | int · `2` | 是 | MainFragment:49、MainWidget:110 |
| 128 | `showWallpaper` | 同名 | boolean · `true` | 是 | MainActivity:54、SettingsFragment:91 |
| 129 | `showPreview` | 同名 | boolean · `true` | 是 | MainFragment:187、SettingsFragment:90 |
| 130 | `showXiaomiWarning` | 同名 | boolean · `true` | 是 | MainFragment:70 |
| 133 | `enabledGlanceProviderOrder` | 同名 | string · `""` | 是 | GlanceProviderHelper:17 |
| 134 | `customNotes` | 同名 | string · `""` | 是 | CustomNotesDialog:18、StandardWidget:323 |
| 135 | `showNextAlarm` | 同名 | boolean · `false` | 是 | GlanceSettingsDialog:146、StandardWidget:294 |
| 136 | `showBatteryCharging` | 同名 | boolean · `false` | 是 | GlanceSettingsDialog:147、StandardWidget:307 |
| 137 | `isBatteryLevelLow` | 同名 | boolean · `false` | 否 | BatteryHelper:13、StandardWidget:309 |
| 138 | `isCharging` | 同名 | boolean · `false` | 否 | BatteryHelper:14、StandardWidget:309 |
| 139 | `googleFitSteps` | 同名 | long · `-1` | 否 | GlanceProviderHelper:111、StandardWidget:328 |
| 140 | `showDailySteps` | 同名 | boolean · `false` | 是 | GlanceSettingsDialog:149、StandardWidget:328 |
| 141 | `showGreetings` | 同名 | boolean · `false` | 是 | GlanceSettingsDialog:151、StandardWidget:366 |
| 142 | `showNotifications` | 同名 | boolean · `false` | 是 | GlanceSettingsDialog:150、StandardWidget:341 |
| 143 | `hideNotificationAfter` | 同名 | int · `1` | 是 | GlanceSettingsDialog:116、NotificationListener:80 |
| 145 | `lastNotificationId` | 同名 | int · `-1` | 否 | ActiveNotificationsHelper:16、NotificationListener:39 |
| 146 | `lastNotificationTitle` | 同名 | string · `""` | 否 | ActiveNotificationsHelper:16、StandardWidget:710 |
| 147 | `lastNotificationIcon` | 同名 | int · `0` | 否 | ActiveNotificationsHelper:16、StandardWidget:343 |
| 148 | `lastNotificationPackage` | 同名 | string · `""` | 否 | ActiveNotificationsHelper:16、StandardWidget:345 |
| 150 | `showMusic` | 同名 | boolean · `false` | 是 | GlanceSettingsDialog:145、GlanceTabFragment:133 |
| 151 | `mediaInfoFormat` | 同名 | string · `"%TITLE, %ARTIST"` | 是 | MediaPlayerHelper:27、MediaInfoFormatViewModel:10 |
| 152 | `mediaPlayerTitle` | 同名 | string · `""` | 否 | MediaPlayerHelper:25 |
| 153 | `mediaPlayerAlbum` | 同名 | string · `""` | 否 | MediaPlayerHelper:27 |
| 154 | `mediaPlayerArtist` | 同名 | string · `""` | 否 | MediaPlayerHelper:27 |
| 155 | `mediaPlayerPackage` | 同名 | string · `"DO_NOTHING"` | 否 | IntentHelper:218、MediaPlayerHelper:94 |
| 156 | `musicPlayersFilter` | 同名 | string · `""` | 是 | MediaPlayerHelper:59、MusicPlayersFilterViewModel:19 |
| 157 | `appNotificationsFilter` | 同名 | string · `""` | 是 | ActiveNotificationsHelper:38、AppNotificationsViewModel:22 |
| 159 | `showEventsAsGlanceProvider` | 同名 | boolean · `false` | 是 | GlanceSettingsDialog:152、StandardWidget:163 |
| 162 | `installedIntegrations` | 同名 | int · `0` | 否 | SettingsFragment:118（观察） |

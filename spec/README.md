# Another Widget 产品契约 v1

基准是 Fork 的 139 版，身份与快照见 [manifest](../baseline/manifest.json)。规格可脱离 Android 源码阅读。页面名称、组件及调用位置的历史证据另见 [Phase 0](../docs/modernization/00-project-context.md)。

## 证据语言

| 标记 | 含义 | 变更规则 |
|---|---|---|
| C · Confirmed Product Requirement | 用户确认的保护目标 | 变更需产品决定 |
| O · Observed Legacy Behavior | 源码或实测可见的旧行为，表中 observed | 首先记录差异。复现路径并不赋予其永久需求地位 |
| I · Implementation Detail | 实现方式、存储与编码 | 可在兼容性证据充分且获准时替换 |
| D · Known Defect | 已知偏差或缺陷 | 单独立项，修复时一起审查受影响的旧断言 |
| U · Unverified Assumption | 假设或测试缺口 | 不能计作通过 |
| P · Proposed Improvement | 提议 | 不得据此自行实施 |

C 保留用户数据、现有 Fork 功能、MainWidget 与 WideWidget 的绑定及尺寸兼容性。不得擅自迁库、替换 Widget 架构、重写框架或大幅调整信息架构。未来方向仍须用户决定。以下未标 C 的产品现状默认 O。

## 功能清单

| 用户任务 | 入口和结果 | 场景 |
|---|---|---|
| 放置和调整桌面 | 选择 4×1 或 5×1，进入配置，编辑共享内容，添加、返回、缩放、刷新及移除 | HOST |
| 编辑和预览 | 首页显示主体与可选时钟。开关即时落盘。壁纸、预览、浅深色及小米提示属于应用体验 | APP |
| 阅读日期、时间和第二时区 | 日期模板、大小写、时钟开关、制式、地点和间距 | DATE、CLK |
| 定制外观 | 对齐、明暗色和透明度、字体来源、两行字号、分隔符与阴影 | LOOK |
| 查看下一事件 | 授权、选择日历、筛选、时间窗、倒计时、地点、翻页和点击 | CAL、TAP |
| 查看天气 | QWeather 主机与密钥、测试与保存、位置、检查周期、温标和图标 | WX、LOC |
| 安排第二行 | 排序音乐、闹钟、电量、备注、步数、通知、问候和事件。按来源配置可用性、超时和过滤 | ROW、MEDIA、BAT、FIT、NOTIFY |
| 管理应用和目标 | 日历、天气、时钟的点击行为。手动刷新，导出、确认恢复、诊断开关、日志导出和清空 | TAP、BG、DATA、APP |
| 支持与外部入口 | 商店支持、反馈、翻译和隐私链接。U 商品在此包名中的可用性。历史集成页没有可见主入口 | 手工检查存在性、不可用和取消，不执行购买 |

## 阅读与执行

1. [设置字典说明](SETTINGS.md) 和 [117 项 TSV](settings.tsv) 给出稳定 ID、默认值与恢复域。
2. [业务规则](BUSINESS_RULES.md)、[桌面与绘制](WIDGET.md)、[数据与备份](DATA.md)、[后台和授权](BACKGROUND.md) 定义跨功能行为。
3. [验收场景](ACCEPTANCE.md) 对应 [原始测试名清单](../baseline/tests.json) 和 [设备 SOP](../docs/handoff/DEVICE_SOP.md)。host 的静态检查不能代替设备断言。

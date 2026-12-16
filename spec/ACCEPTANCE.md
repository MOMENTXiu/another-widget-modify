# 行为验收与证据等级

每条均以全新合成数据起步。ID 与 settings.tsv 的 acceptance 关联。SET 适用于每行，斜线后是手工或自动补充的业务场景。O 记录旧实现，C 为确认的保护边界，D 为独立缺陷。自动部分只覆盖明确列出的断言，其余按手册取证。状态见 baseline/manifest.json。

| ID | 输入与操作 | 预期与观察点 | 执行入口 |
|---|---|---|---|
| SET | 依 ID 删除单键、读默认、反射写入同类型不同值、读取原始键，再移除。对导出字段校验类型与边界 | O 每个旧键均能双向读写。C 原值须可迁移。原始存储探针允许超出 UI 域，不等于 UI 应接受 | settingsStorageAndDefaults、schemaAcceptsOnlyTheAuditedSetAndBounds、qa/contracts.py |
| APP | 两实例下切换主题、隐藏预览、拒绝壁纸、忽略小米提示、开关诊断 | O 预览隐藏不移除桌面，拒绝不阻止启动。诊断关闭不再追加。历史集成无新入口 | DebugLoggerInstrumentedTest、runtime.py 启动段，余手工 |
| TAP | 日期、天气、时钟各选默认、无动作、刷新与已卸载包。切换事件详情 | O 区分普通与强制详情热点，名称仅摘要，旧事件应用字段不产生入口。C 数据源不因点击目标改变 | 手工逐热点记录 |
| CLK | 开关时钟，12/24 小时切换，选择第二时区后清空其中一值，变更字号和边距 | O 双值齐备才显示副时区。24 小时制不显示 AM/PM。D 声明 90 启动变 32，16 无法导入 | upgradeFixture、versionOneFixtureIsPartiallyAcceptedWithoutWriting，余手工 |
| DATE | UTC 2025-01-01，固定模板、空模板、非法模板与两个大小写开关 | O 固定结果 Wed, Jan 01。全大写优先，异常回退默认，避免空白 | widgetBitmaps 固定值，余手工 |
| LOOK | 三种对齐 × 两个宽度，依次切明暗、字体、透明度、间距、阴影 | O 字色与透明度分开，主副行独立。C 两个尺寸均能显示主体。D 启动字号修正、系统字体恢复 | widgetBitmaps、qa/visual.py，余手工 |
| CAL | 同日跨年、全天、FREE、拒绝、邀请、接受、未响应，排除 ID 7 和 11。切时间窗及翻页 | O 定时先于同日全天，FREE 可排除，未响应独立。时间窗编码见 BUSINESS_RULES。详情地址空回退时间。C 重复事件不折叠 | sameDayTimedBeforeAllDayAcrossYearBoundary、eventFiltersAndExclusionStorage、upgradeFixture，翻页手工 |
| WX | 无序预报，从 UTC 00:59:59.999 推进到 01:00，检查末小时后 3h 和多 1ms，写入损坏缓存。更改单位和凭据 | O 切换整点，等于阈值有效，多 1ms 无结果。损坏缓存不崩溃。无可用小时可能保留旧画面。C 不泄露密钥 | WeatherLogicTest、forecastDriftBoundaryAndUnsortedHours、cachedHoursSurviveSerializationAndMalformedInput，凭据使用模拟响应 |
| LOC | 自动与手动切换、拒绝定位、同区及跨区、最近定位过期 | C 自动坐标不导出，手动坐标可恢复。O 仅有效区域变化触发更新路径，当前定位资格与地址意愿分开 | LocationChangeLogicTest、coordinatesAndCredentialBoundary，系统授权另测 |
| ROW | 备注置顶、清空、插入专属事件，再启用事件参与排序。切下一闹钟和问候 | O 专属优先，否则首个可用。闹钟剩余须大于 5 分钟。D 夜间问候条件不可达 | legacyEncodingIsIndependentOfEnumOrder、widgetBitmaps，时序手工 |
| BAT | 合成 15%、16%、充电中、满电 | O 充电优先，满电单列，低电边界 15%。D 分支与开关组合另记录 | 手工 |
| FIT | 无 Fit、撤销授权、零步与正步数 | O 缺失时不列候选，正步数且有授权才可显示 | 手工，禁接个人账户 |
| NOTIFY | 合成通知连续到达、清除，测试过滤及各超时，撤销读取访问 | O 空过滤全选，超时或移除后失效。D 旧定时器可能误清新消息 | 手工 |
| MEDIA | 合成会话无标题、有标题缺艺人、包名过滤、模板换行 | O 标题为空不显示，默认模板无艺人回退标题，热点打开对应包 | 手工 |
| HOST | 绑定两个组件，请求 250/340dp，第一项改 280，触发全量，移除第一项 | C 实例彼此独立，第二项仍可用。O 主体宽为上限扣 8dp，点击广播只带当前 ID | realBindingsResizeAndRemoval、explicitRefreshKeepsIdsAndFlowSeparate。Launcher 实际点击另测 |
| DATA | 导入 fixtures/v1.json，取消、确认、重新打开。再做覆盖升级 | C 不清库、不隐式覆盖缺项，排除凭据和缓存。O 合法 6 项，其余跳过。重复事件保留十字段 | BackupManagerTest、BackupInstrumentedTest、upgradeFixture、versionOneFixtureIsPartiallyAcceptedWithoutWriting |
| BG | 注册两次、撤销日历监听，拒绝→授权→撤权，天气开关和重启 | O Job 1005 唯一，撤销后消失，拒绝读取为空。天气和位置独立。D 重排不同步 | calendarJobIsReplacedAndRemoved、permissionIsIndependentOfPreference，重启手工 |

# Another Widget · Android 17 改造前审计

2026-12-16 · Phase 0 · 工作树基线 `main@09b728a`。结论适用于当前本地文件，单独检出 HEAD 会缺少 5×1 入口。没有改变应用、数据库或交互。

## 先看结论

1. **可以把 API 37 作为明确目标。** 本机有正式平台。独立样例用原 Event 模型成功生成 Realm 代理并打包。默认 AGP 9 DSL 与官方 Realm 插件有实测冲突，临时兼容开关有期限。[依赖与版本实测](02-dependency-audit.md)
2. **两个问题需要分别放行。** 当前 Release 被资源 Lint 阻断。未签名中间产物另有 8/16 个 ZIP 条目、15/16 个 ELF 文件不满足本项目的全 ABI 阈值。仅去掉支持模式就能移除 12 项，但图标阴影仍调用平台 RenderScript。[原生库逐项证据](03-native-compatibility.md)
3. **升级有文件格式风险。** 本地 Realm 只发现日历 Event，配置在 Kotpref。官方 10.19.0 是首选验证对象，需先做旧文件副本、禁用删库兜底并验证回退。备份 JSON 无法回滚整库。[架构与数据流](01-architecture-audit.md)
4. **两个入口共享一套设置。** 个性化是全局的，尺寸、绑定和热点依赖实例。以预览为中心保留 XML 和 RemoteViews。先审议 [117 项属性与页面语义](04-ui-semantic-inventory.md)、[设计方向与线框](05-ui-design-proposal.md)。
5. [分阶段迁移与 Android 17 行为清单见 06](06-migration-plan.md)，[构建记录、设备与回归矩阵见 07](07-validation-report.md)。当前没有可发布的 Android 17 APK。

## 代码边界

- `settings.gradle` 只含 `:app`。主包路径 `app/src/main/java/com/tommasoberlose/anotherwidget/`，后文 Kotlin 路径均相对此处。资源路径相对 `app/src/main/res/`。101 个生产 Kotlin 文件，5 个 JVM 和 3 个设备测试文件。工作树主源码包含 Manifest 在内有 227 个 XML。检查了构建脚本、Git 历史与差异、主源码及资源引用、测试和合并清单。图片、字体等按用途盘点，未做逐像素验收。
- `origin/upstream@0a28743` 到 HEAD 变化 84 个文件。`28ecf48` 变更包名、单一 QWeather、无 GMS 天气定位和 SAF 备份。`99d036f` 与 `96c147c` 增加并调整可选诊断。`6ae770a` 拆开定位和预报刷新。`09b728a` 改版本名。保留这些功能，不回填旧供应商。`.github` 只有资金信息与 issue 模板，未发现 Actions 或仓库自定义提交规则。
- 应用 ID `cc.hikamous.anotherwidget` 与 Kotlin 包名不同，版本 `139 / 2.3.4-hikamod.1`。未来显式 namespace 沿用源码包。升级保留 ID、签名、Provider 全类名、偏好文件/键/类型以及备份格式。正式安装升级另需更高 versionCode。上游 Play 包无法作为本 Fork 的覆盖升级样本。

## 未提交内容也是产品基线

| 工作区文件 | 需保留的差异 |
|---|---|
| README、app/build.gradle | 新桌面说明、compile 30 → 31 |
| AndroidManifest、values/strings、xml/the_widget_info、未跟踪的 xml/wide_widget_info | 原 MainWidget 名称不变，两个标签、两套尺寸和缩放约束。两 Provider 均 exported=false |
| ui/widgets/MainWidget、helpers/IntentHelper | WideWidget 继承，聚合两组件 ID，空集直接返回，显式广播携带 ID 与调试 flow |
| StandardWidget、AlignedWidget、MainActivity | 背景改为当前 ID 的 immutable 广播，配置完成时主动刷新后回传 ID |

初始 10 个已跟踪修改加 1 个未跟踪文件。`git diff | shasum` 为 `712c45a5df77755d08541ce9f8ed0195a2f3444c`（不含未跟踪文件）。后续建立可复现分支时必须包含 wide XML，不能只复制 tracked diff。审计提交范围限于本文档目录。

## 文档与代码的差异

README 写作 hubert，Gradle 和 APK 为 hikamod。README 的定位周期与 15 秒说明已落后，实际有独立每小时检查、5 秒 NETWORK 请求和区域判断。天气按用户周期读取预报，3 小时是缓存阈值。无可用小时不一定清掉上一次画面。隐私说明仍指向上游作者，未完整说明 QWeather、时区查询、手动坐标备份、诊断日志。后续按实际数据流修订，不据 README 恢复旧逻辑。

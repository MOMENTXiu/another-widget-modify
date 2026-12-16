# S00 规格仲裁与路线决议（已冻结并落地）

**状态**：2026-12-16 已冻结并通过 M1–M3 实现、Codex Headless（`gpt-6.3-astra`, `high`）多轮独立审查与 Android 17 真机验证，合入 `main`（`c33254a` / `v2.3.5-hikamod.1`，`versionCode 140`）。  
**基准提交**：Before 参考固定 `1f4004c`，S00 冻结提交 `82370f1`，合并交付提交 `c33254a`。  
**范围**：记录 [DECISIONS.md](DECISIONS.md) 中 `D07`、`D08` 及 [KNOWN_ISSUES.md](KNOWN_ISSUES.md) 中 `K01`、`K03`–`K09` 的路线与产品裁决，未改动 `baseline/`、`spec/` 或 `qa/` 保护门槛。

---

## 1. 已拍板路线总览（D07）

| 维度 | 决议 | 理由与影响 |
|---|---|---|
| **总体范围** | 完整推进：Android 17 / 16 KB 底层现代化 + 历史关键缺陷修复 + UI 渐进改版 | 按 G1→G2→G3→G4→G5 顺序推进，底层基座与核心行为稳定后再落地 UI 改版 |
| **Android 平台** | `compileSdk 37` / `targetSdk 37` / `minSdk 36` | 专注 Android 16+ 现代设备，旧机留在已装旧版；独立提交 `minSdk` 变更，清除 multidex 与旧版本兼容包袱 |
| **构建工具链** | AGP 9.5.x + Gradle 9.6.x + 内置 Kotlin 2.2+ + KSP（移除 Realm 后不再需要 `legacy-kapt` 与 `-Pandroid.newDsl=false`） | 摆脱 AGP 9/10 旧 DSL 弃用风险；先核对 Glide 是否需要注解处理器 |
| **数据持久化（K04）** | **迁移至 Room 并彻底移除 Realm** | 源码核实 Realm 仅缓存系统日历 `Event` 一张表（3 个文件引用），用户偏好全在 `SharedPreferences`（Kotpref）。连同移除 RenderScript 支持模式后达成 **零 `.so` 原生库**，天然 100% 通过 16 KB 页大小合规并显著减小 APK 体积。升级时保留原 Realm 文件不删，首次运行由日历同步/兜底重建缓存 |
| **原生与图像（K03）** | 移除 `renderscriptSupportModeEnabled` 与平台 `android.renderscript.*`，以纯软件 Bitmap / Canvas / `BlurMaskFilter` 重写图标阴影 | 零 `.so` 目标；阴影核与透明度需对照 Before 基准图校准 |
| **桌面 Widget** | **保持 `RemoteViews`**（不迁 Jetpack Glance） | 完整保留 `MainWidget`（4×1）与 `WideWidget`（5×1）两个 Provider 组件名、尺寸、绑定与点击契约；补齐 target 37 位图内存预算控制 |
| **配置页 UI 技术栈** | **Jetpack Compose（Material 3 Expressive + 动态取色）** | 回退色基于现有 `#0092CA` 生成日夜角色；Widget 显式色值与透明度保持独立不受影响 |
| **配置页信息架构** | 采纳 [05-ui-design-proposal.md](../modernization/05-ui-design-proposal.md) 重组方案 | 常驻预览 +「内容（时钟/日历/天气/第二行）」「外观（布局与背景/字体与日期）」「点击行为」「应用设置」；事件行为收回日历页；支持平板双栏与预测返回手势 |
| **遗留第三方 SDK** | **移除 Play Billing 捐赠内购与占位 Firebase/Crashlytics**；保留纯本地诊断日志；Google Fit 按需评估保留或移除 | 自维护 Fork 包名下内购与占位 Firebase 不可用，移除可消除发布链与隐私风险（K09） |

---

## 2. 历史缺陷与行为裁决（D08 / K01–K09）

以下裁决作为契约变更提案，待用户审阅确认后由 S00 同步更新 `spec/` 与新版测试门槛（不改动 `1f4004c` Before 基线和历史断言）：

| ID | 旧行为 / 现状（Before） | 新期望（裁决） | 负责包 | 验收与回退 |
|---|---|---|---|---|
| **K01 Release 资源** | 43 条 `ExtraTranslation` + 5 条 `MissingDefaultResource`，`lintVitalRelease` 阻断 | 核查 9 个缺失默认资源的键与夜间资源引用：有业务用途的补齐默认资源，证实无用的清理冗余翻译，确保 `lintVitalRelease` 零 Fatal 通过 | S01 | 独立提交，失败仅回退资源提交 |
| **K02 Debug Lint** | 53 Fatal / 90 Error + 2 条内部分析异常 | 随 AGP 9 / Kotlin 2 / Compose 升级逐项清零新错误，不关闭 Lint 检查 | S01 / S19 | 保留新旧诊断对照 |
| **K03 16 KB 对齐** | 15/16 ELF 与 ZIP 不合格，API 37 弹出兼容提示 | 移除 Realm 与 RS 支持库实现 **零 `.so` 纯净包**，验证 API 37 16 KB 设备无兼容模式弹窗 | S01 / S10 / S16 | `inspect_apk` 升级至 modern 策略 |
| **K04 持久化与事件** | Realm 10.4.0 删库回退与重复实例游标风险 | 迁至 Room（保留 `Event` 十字段语义、排序、重复实例区分与游标行为），**禁止删库兜底**；升级时保留旧 Realm 文件不删除，通过日历同步与数据等价测试验证 | S10 | 独立 Room 迁移提交，保留旧文件与偏好快照可回退 |
| **K05 字号与备份** | 冷启动 `calibrateVersions` 误校正用户大字号；备份校验拒绝合法值（如时钟 `16`、字体 `0`）；下载字体查询串不导出 | 取消对合法大字号的重复强制校正；对齐备份 v1 导入白名单与合法值域（接受时钟 `12–18`、字体 `0` 等合法配置）；明确下载字体导出行为并补往返测试 | S02 / S11 | 保留 v1 备份格式向后兼容，旧备份仍可导入 |
| **K06 后台与调度** | `setEventUpdate` 时间比较写反、`NotificationListener` 撤销 ID 不一致、FGS 缺类型/权限检查、未声明精确闹钟/通知权限 | 全面适配 target 37：修复时间比较与撤销 ID、先查开关与权限再调度、日历与持久网络改用唯一 Work/本地有限查询、手动位置完全绕开定位服务、非精确闹钟优先并处理拒绝回退 | S12 / S14 / S15 | 固定时钟单测 + 模拟器权限/重启回归 |
| **K07 来源与候选** | 同区手动刷新不拉新预报、首定位等待下周期、日历撤权后残留旧缓存、夜间问候空值、Fit 优先级 Bug | 按合理产品语义逐项修复，每项配独立红绿单测 | S12 / S13 / S14 | 逐域对照测试，可按域回退 |
| **K08 平台行为** | target 30 缺 `exported`、`PendingIntent` 可变性、未适配 edge-to-edge / 预测返回 / Widget 位图预算 | 显式声明组件 `exported` 与 `APPWIDGET_CONFIGURE`、全量审查 55 处 `PendingIntent`、`OnBackPressedDispatcher` + Insets + RemoteViews 位图预算统计 | S15 / S17 / S18 / S19 | API 36/37 模拟器全量设备验证 |
| **K09 发布链与 CI** | 远端 CI 运行 `49727715149` 仍有 3 条 `ObsoleteLintCustomCheck` 指纹差异与云端模拟器启动超时 | 清理 Billing/占位 Firebase；S01 切 AGP 9 后同步收口 CI host 与设备矩阵策略 | S01 / S19 | 保留本地隔离验证记录 |

---

## 3. 对工作包清单的调整影响

基于上述决议，[WORK_PACKAGES.md](WORK_PACKAGES.md) 中下列工作包的技术口径同步更新：

1. **S01（构建基座）**：升级至 `compileSdk 37 / targetSdk 37 / minSdk 36`、AGP 9.5+、Gradle 9.6+、内置 Kotlin 2.2+、KSP；**前置修复 K01 Release 资源**；引入 Room 与 Jetpack Compose（Material 3 BOM）依赖；移除 Realm 插件、RenderScript 支持开关、Play Billing 与占位 Firebase/Crashlytics。
2. **S03（设计系统）**：由 XML Material Views 改为 **Jetpack Compose Material 3 Expressive 设计系统**（主题、动态取色与 `#0092CA` 回退、常驻预览容器、通用设置行/开关/滑杆/色板/底部面板组件）。
3. **S10（持久化）**：由 Realm 升级改为 **Room 迁移**（`EventEntity` / `EventDao` / `EventDatabase` / `EventRepository` 替换），确保零 `.so` 与重复事件/游标等价，不删原 Realm 文件。
4. **S16（图像阴影）**：彻底移除 `android.renderscript.*`，以软件 Bitmap / `BlurMaskFilter` 实现 `applyShadow` 并对齐基准图。
5. **S18（配置页面）**：基于 S03 Compose 组件，按 [05-ui-design-proposal.md](../modernization/05-ui-design-proposal.md) 信息架构逐页重建配置界面（预览 + 内容/外观/点击行为/应用设置），移除已下线的捐赠内购入口。
6. **S19（整合装配）**：完成 Compose Navigation 与双入口（应用启动 / `APPWIDGET_CONFIGURE`）接线、edge-to-edge Insets、预测返回手势及全量回归。

---

## 4. 待用户确认放行项

审阅本决议后，如需推进下一阶段，请确认：
1. 是否批准冻结上述 S00 决议（作为 G1 退出依据）？
2. 是否同步授权开启 **S01（构建基座 + K01 资源修复）** 的独立 worktree？

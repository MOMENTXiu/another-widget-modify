# Before Baseline Validation Report

2026-12-16，参考版本 1f4004c，测试与规格 cda5a46。所有实际安装均在本机临时模拟器，arm64，应用 target 30。数据均为合成值。原始环境和文件指纹见 [机器清单](../../baseline/manifest.json)，实际测试名称见 [tests](../../baseline/tests.json)。

## 复现与主机检查

| 项目 | 状态 | 实际证据 |
|---|---|---|
| 参考源树 | PASS | 从 Git 对象校验 tree 和 1082 个文件，独立导出后 app/src/main 无差异。原有 11 项包含在 Before |
| Debug | PASS | 原工作区 acbeaebd…，独立复建 494c748a…，与 Phase 0 重建包同 SHA-256 |
| 旧 JVM | PASS | 原始树 71 项，保留原五个文件。详情见下表 |
| 新 JVM 与编译 | PASS | 76 项无缺失、无跳过。Debug 和 androidTest APK 成功。5 组依赖解析集合匹配 |
| 设置契约 | PASS | 117 条声明、键和稳定 ID，设备读写与默认值，83 条白名单和恢复边界。自动定位仅 81 项 |
| Debug Lint | KNOWN_FAILURE | Fatal 53、Error 90。Phase 0 有 957 条 Warning，离线原树 945，clean 验证 941。减少项为 12 条 GradleDependency、4 条 ObsoleteLintCustomCheck。不能当作修复。两次内部分析异常仍在 |
| Release | KNOWN_FAILURE | lintVitalRelease 的 48 个 Fatal 仍阻断，--continue 得到 75d47b62… unsigned，仅供检查。没有发布包 |
| ZIP 与 ELF | KNOWN_FAILURE | 工作区及隔离 Debug 13/16 ZIP 不合格，Release 8/16。三个 APK 各 15/16 ELF 文件、46/48 LOAD 不合格。详见 [native](../../baseline/native.json) |
| 策略负控 | PASS | 6 个独立脚本测试覆盖同数替换、漏 ABI、已有测试跳过、阈值、颜色与 Modern 禁止继承。对真实 Debug 运行 inspect_apk，legacy 明示两项 KNOWN_FAILURE，modern 两项 REGRESSION 且退出 1 |
| CI 定义 | PASS | 本地 actionlint、shellcheck、脚本与隔离 host 执行。远端运行暴露的环境问题及修复记录见下文 |

[host-report](../../baseline/host-report.json) 中设备未执行指 host 作业本身。实际设备证据单列。无获准的生产改动，观察到的历史问题未改。此次没有发现超出已登记的主机失败。

## 71 项真实覆盖

| 原测试类 | 数量 | 被测行为 | 不覆盖 |
|---|---:|---|---|
| BackupManagerTest | 18 | JSON 外层、格式与版本、部分校验、过滤、导出隐私 | SAF 选择器、实际写盘、恢复后调度 |
| DebugLogTest | 11 | 日志格式、时间、敏感值处理和辅助逻辑 | 实际文件目录、Android 服务与权限 |
| LocationChangeLogicTest | 24 | 最近位置判定、位置来源、刷新策略、地区判定与故障回退 | 系统定位回调、后台存活和真实精度 |
| WeatherLogicTest | 17 | 时区偏移、小时选择、缓存时效、图标和网络错误分类 | 实时 HTTP、渲染、供应商可用性 |
| ExampleUnitTest | 1 | 示例算术 | 无业务覆盖 |

新增 5 项 JVM 覆盖 UTC 跨年排序、乱序预报与 3 小时边界、枚举及周期、v1 混合文档、逐条恢复校验。旧 12 项仪器测试包含备份 3、日志 8、应用身份 1。新增 10 项设备测试含逐键持久化、手动与自动坐标、缓存损坏、日历过滤、Job 1005、权限状态、刷新 Intent、真实绑定、位图和覆盖夹具。名称不是覆盖率，不声称全路径已测。

## 运行矩阵

| 系统与页大小 | 执行证据 | 判定 |
|---|---|---|
| Android 16 AOSP · 4096 | [运行](../../baseline/runtime.json) · [图像](../../baseline/visual-36.json) | PASS，另单独执行原 12 项。两轮安装间六张主体图逐像素一致 |
| Android 17 AOSP · 4096 | [运行](../../baseline/runtime-37.json) · [图像](../../baseline/visual-37.json) | PASS，在跨指纹阈值内 |
| Android 17 Google APIs · 16384 | [运行](../../baseline/runtime-37-16k.json) · [图像](../../baseline/visual-37-16k.json) · [系统提示](../../baseline/visual/16kb-warning.png) | KNOWN_FAILURE，系统明确报告 APK 和 ELF 对齐失败。139 和 140 的 pageSizeCompat 均为 6，兼容模式下功能断言完成 |

每个成功的控制流程都有 21 个主套件用例、同一日历权限用例额外授予与撤销各一次，以及一个升级用例分三次进程调用，共 22 个不同测试方法。host 测试分配两个实际系统 ID，修改首个宽度、读取两份宿主位图、移除首个检查第二个仍存在。这里的宿主是测试 AppWidgetHost，不能替代 Launcher 手势。覆盖控制实验在 139 上写入，140 仅改版本号，同签名覆盖后两次重开检查两条同 eventID 事件的全部字段、偏好和旧字号校正。UI 启动截图采集在控制包，六张主体图在 139。

初次在 Android 17、16 KB 上启动时，配置页前出现系统警告。原脚本正确拒绝把不可见页面判为通过。随后在全新安装重跑，保留提示并只点当次 OK，再拒绝存储权限和验证首页。未修改系统检测或关闭以后提示。

## NOT_VERIFIED

- HyperOS、真实桌面长按添加、完成与取消、拖动手势、五列实际格数、所有点击及最后实例的生命周期。
- 设备重启、长期 Doze、实际天气与日历提供器、自动定位跨区域、媒体、Fit、支付、动态色及全部无障碍组合。
- 正式签名升级、真实历史库或跨 schema、新版 target 37、无兼容模式的 16 KB 原生合规、RELRO、最终发行包。
- GitHub Actions 云端、Linux x86_64 AVD、分支保护和外部独立审查。已连接的个人设备未执行运行测试。

## 远端 CI 复核

[运行 49715949332](https://github.com/MOMENTXiu/another-widget-modify/actions/runs/49715949332) 的证据与门禁步骤通过，三个任务随后均在 `sdkmanager: command not found` 处终止，尚未执行构建和设备测试。托管 Ubuntu 24.04 已提供 Android SDK，但没有把命令行工具加入 PATH。本轮仅修改工作流，以 ANDROID_HOME 定位 sdkmanager 和 avdmanager，未改变测试断言、Legacy 失败集合或生产代码。该链接记录修复前的失败。[第二次运行](https://github.com/MOMENTXiu/another-widget-modify/actions/runs/49716551244) 已进入实际 Gradle 检查，确认 76 项 JVM 通过，Release 仍因 48 个 Fatal 失败，ZIP/ELF 仍为 KNOWN_FAILURE。设备任务继续暴露 `adb` 未进入 PATH，已补齐 platform-tools。Lint 误报来自 Gradle 缓存绝对路径，现以 `lint.jar` 前的依赖目录作为 registry 身份，新增负控保证依赖库替换仍会产生差异。上述修正只处理环境与证据可移植性，未改变历史失败集合或应用行为。第三轮进一步暴露同一步骤内 PATH 生效时机和 AVD 未被 emulator 识别的问题。第四轮已确认 `adb` 可用，但 emulator 报 `Unknown AVD name [reference]`，启动等待超时，设备套件仍未执行。Lint 基线现与脚本使用相同的归一化键，键总数和出现次数不变。工作流现列出 AVD、检查 emulator 是否提前退出，并在设备在线后继续等待启动完成。[第五轮运行](https://github.com/MOMENTXiu/another-widget-modify/actions/runs/49727083809) 已找到并初始化 AVD，但日志在启动初期停止。随后 `31d4886` 改为直接跟踪后台进程 PID 并显式关闭 metrics 提示，对应[第六轮运行 49727715149](https://github.com/MOMENTXiu/another-widget-modify/actions/runs/49727715149) 的实测结果如下：
- **Host 作业（`Contracts, build and known-failure comparison`）**：`contracts` PASS、`build-unit-dependencies` PASS（76 项 JVM + androidTest APK 编译成功）、`native-debug` 与 `native-release` 为预期 `KNOWN_FAILURE`；失败点为 `lint-release REGRESSION`，报出 3 条 `Warning|ObsoleteLintCustomCheck`（`jetified-annotation-experimental-1.0.0`、`appcompat-1.2.0`、`fragment-1.2.4`），属云端 Ubuntu Runner 与本机缓存/诊断指纹差异。
- **Device 作业（`runtime (36)`、`runtime (37.0)`）**：AVD 创建成功，但 `Boot disposable offline AOSP device` 在约 6 分钟等待后超时退出，设备套件仍未执行，保持 `NOT_VERIFIED`。

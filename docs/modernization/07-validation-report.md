# Phase 0 验证记录

2026-12-16 · macOS arm64 · `09b728a` 加 [00 所列未提交内容](00-project-context.md)。**可复建旧 Debug，旧 Release 未放行。API 37 只验证了隔离样例。** 无 APK 作为本阶段升级交付物。

## 执行范围

- 初始环境仅有 SDK Platform 37.0 rev 2 和 Build Tools 36.0.0，默认 Temurin 21.0.11，未安装 NDK。初次 `./gradlew :app:tasks --no-daemon` 因 app/build.gradle:14 必读 apikey.properties 而失败，随后的 compileSdk 缺失是配置中断的次生错误。按 README 使用临时占位配置后 tasks 成功，旧 SDK 解析器对 37.0 发出 NumberFormatException，不能据 tasks 成功推断支持 37。旧 AGP 自动补装 SDK Platform 31 和 Build Tools 30.0.2，Wrapper 下载 6.7.1。仓库内临时配置已移除。
- 在仓库外复制当前源码、资源（含未跟踪的宽版 XML）、Gradle 与 ProGuard 配置，以临时 Zulu 11.0.33.1、无业务凭据的占位配置复建。无签名发布配置，未访问用户数据库，未发送天气请求。扩展样例用 Temurin 21。临时工程与构建日志不作为仓库依赖。
- 现有 Debug 经 aapt 确认 ID cc.hikamous.anotherwidget、139 / 2.3.4-hikamod.1、31/30/23 以及两个 Provider。原文件与重建包哈希不相同，原生库内容全部相同。两个变体合并 Manifest 都只发现 MainActivity 和 NotificationListener 带过滤器而未显式声明 exported。
- 227 个主源码 XML 通过结构解析，逻辑和视觉正确性另行验证。`adb devices` 无设备，本机 SDK 的 system-images 为空，未发现可运行 AVD。未运行安装、覆盖、读写数据库或屏幕测试。

## 测试与构建

| 操作 | 状态 | 证据或限制 |
|---|---|---|
| :app:dependencies --configuration debugRuntimeClasspath | 通过 | 解析含 Realm library、Kotlin extensions、annotations 10.4.0，未见 FAILED 依赖 |
| :app:testDebugUnitTest | 通过 | 5 份 JUnit XML，BackupManager 18、DebugLog 11、LocationChangeLogic 24、WeatherLogic 17、示例 1，共 71，0 失败/错误/跳过 |
| :app:assembleDebug | 通过 | 隔离旧版构建成功，包含两尺寸工作树 |
| :app:assembleDebugAndroidTest | 编译通过 | 生成 app-debug-androidTest.apk。3 个测试类共 12 个用例，执行 Pending |
| :app:lintDebug | 失败 | XML 为 Fatal 53、Error 90、Warning 957。非警告中 MissingTranslation 83、ExtraTranslation 43、MissingDefaultResource 10、MissingPermission 4、LintError 2、Orientation 1。权限指向 Extensions:216 与 LocationService:311/326/339，方向指向 glance_provider_settings_layout:55。旧分析器在 CustomFontActivity 报内部错误，覆盖不完整 |
| :app:assembleRelease --continue | 失败 | lintVitalRelease 失败，Fatal 48。并行打包步骤生成 app-release-unsigned.apk，仅用作对齐证据。未排除任务、未关闭检查。旧日志还出现 JNA 加载及分析栈错误，升级后须再跑 |
| 去掉 RS 支持开关的临时副本 | 通过构建和 JVM，未通过对齐 | 旧 Debug 与 71 个测试通过，.so 从 16 减到 4。图像回归 Pending |
| API 37 原 Event + AndroidX 扩展样例 | 默认 DSL 失败，过渡配置打包通过 | [02 步骤与边界](02-dependency-audit.md)。KAPT、代理、transform、Dex。aapt 37/37/36，包名 org.example.probe。未包含整个应用 |
| 实际 APK 检查 | 原应用失败，样例 ZIP/LOAD 通过 | [03 逐 ABI 结果](03-native-compatibility.md)，测试的是打包和加载段，16 KB 运行 Pending |

Release 43 个 ExtraTranslation 来自 action_open_provider、api_key_info_all_set、api_key_subtitle_1–3、api_key_title_1–3 各 5 项及 next_alarm_warning 3 项。另 5 项是仅夜间 5 档密度有 round_horizontal_split_2，当前布局引用的是不同名称 round_horizontal_split_24。未将历史资源擅自删除或把旧供应商界面重新加回。

## 实测文件指纹

| 产物 | SHA-256 | ZIP 不合格 / 总数 | ELF LOAD 不合格文件 / 总数 |
|---|---|---|---|
| 工作区原 Debug | `acbeaebd3a1ef5ccb383424f61082ebcfd92b052738c88958117e75aa41208d2` |13/16|15/16|
| 隔离旧 Debug | `494c748aa91f7ca898db6be0d917a1ce3d9c41f18a3a42ae71da8bb430b2e51e` |13/16|15/16|
| 隔离旧 Release 未签名 | `75d47b6295db1ec81054eb0147145f7dd2c75ec05a29c66877a6e617a8c7479f` |8/16|15/16|
| 旧版仅去 RS support | `936170160331f69d61d3509245902a6d102d85c6b7703586259a01cb5be33f32` |3/4|4/4|
| 37 原 Event 最小样例 | `b2619ab141974da4de31671363dd20f1acb9969aebe356a6689f3fc9c05203ee` |0/4|0/4|
| 37 原 Event + AndroidX 扩展样例 | `3491e6cd9ceecbf999e59e64d20994d43ffd0430d9da5cec348f1d948f3be24a` |0/4|0/4|

## 待执行矩阵

下列均为 **Pending**。每个可用组合记录系统 build、API、ABI、getconf PAGE_SIZE、Launcher 版本/网格、应用版本/签名、前后截图与失败日志。HyperOS 实际页大小必须实测。不能用另一种宿主或页大小代签。

| 系统 | AOSP 4 KB | AOSP 16 KB | HyperOS 4 KB | HyperOS 16 KB |
|---|---|---|---|---|
| Android 16 / 36 | Pending | Pending | Pending | Pending |
| Android 17 / 37 | Pending | Pending | Pending | Pending |

| 行为 | 准备、动作与判据 |
|---|---|
| 冷启动与升级 | 旧同签名包准备自定义偏好、日历库和两实例。覆盖安装再冷启两次。核对 117 个键的配置/缓存差异、Event 十字段及重复实例、全局游标、Provider ID，禁止删库重建冒充升级 |
| 创建与配置 | 单独和同时添加 4×1/5×1，点添加、返回、取消手势、旋转及连续进入。RESULT_OK 仅对应本次 ID。普通打开无残余添加按钮，根返回语义不丢 |
| 渲染、尺寸与刷新 | 两者三种对齐、最小宽、缩放、横竖、五列铺满、长文本、高密度、系统大字。比对预览和宿主、阴影档位、热区、应用目标和内存。点击背景仅重绘当前，编辑偏好更新全部。移除一种不能停另一种 |
| 天气与定位 | 手动免授权、自动近似/精确/拒绝/撤权、无坐标、同区/跨区、断网与恢复、错误凭据、主机与签名限制、缓存越界和温度切换。区分测试与保存，避免旧响应覆盖新选择 |
| 日历、日期时间 | 空日历、全天、重复、已拒绝、无地址、倒计时、跨日与夏令时、12/24 小时、第二时区。验证翻页、筛选、事件/地图点击、权限撤销后无残留展示 |
| 第二行与后台 | 顺序、通知移除与超时、音乐过滤、闹钟、电量、问候、Fit 缺失。对照节电、Doze、精确闹钟被拒、后台启动受限、进程重建、重启和包替换后任务是否漏排或重复 |
| 外观与无障碍 | 浅/深/跟随、动态色开关环境、透明度、下载字体失败、200% 字体、TalkBack、RTL、系统栏、IME、分屏。动态色尚未实施，不填通过 |
| 备份与诊断 | 自动/手动位置、非法 JSON、新版本、部分无效值、字体边界、取消与恢复后重启。导出不带密钥，关闭日志无新增，清空有正确反馈 |
| 最终交付 | 新 Release 的完整 lint、单测、设备测试、签名与安装、所有 ABI ZIP/LOAD/RELRO、16 KB 无兼容模式启动和数据库读写。记录最终哈希与剩余限制 |

本阶段主要技术债按优先级收录在 [06](06-migration-plan.md)。上述设备项没有通过结论。

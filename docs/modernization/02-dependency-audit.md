# 构建与依赖决策

## 实际基线与建议

当前 [根构建](../../build.gradle)、[app 配置](../../app/build.gradle) 和 [Wrapper](../../gradle/wrapper/gradle-wrapper.properties) 使用 Groovy，未用版本目录或锁文件。依赖版本通过旧版 `:app:dependencies --configuration debugRuntimeClasspath` 交叉检查。镜像在 Google、JitPack 和 Maven Central 前面。构建需 sdk.dir、带引号的 GOOGLE_API_KEY 和包名匹配的 google-services.json。后两者的占位值只能验证编译，不验证字体目录或 Firebase。

| 层 | 当前 | 首选实验基线与选择依据 |
|---|---|---|
| Android 平台 | compile 31 / target 30 / min 23 | compile 37、target 37。建议 min 36，覆盖给定设备并允许清除旧分支。旧机仍能使用已装版本但不能升级。独立提交 min 变更，先验证数据和备份 |
| AGP / Gradle | 4.2.0 / 6.7.1-all | 9.5.3 / 9.6.0，正式补丁版，支持 API 37。保留 Groovy，更新 wrapper 脚本、jar、校验和。未选 9.6 RC。[官方矩阵](https://developer.android.com/build/releases/agp-9-5-0-release-notes) · [Google Maven](https://dl.google.com/dl/android/maven2/com/android/tools/build/gradle/maven-metadata.xml) |
| JDK / 字节码 | 旧版用隔离 JDK 11，Java 和 Kotlin 各 1.8，kotlinOptions 重复 | 样例使用本机 Temurin 21.0.11，AGP 最低 17。建议 Gradle JVM 21、应用 Java/Kotlin 字节码统一 17，后者仍需全量试编 |
| Build Tools / NDK | 明写 29.0.3 被 AGP 提至 30.0.2，启用 RS support | 取消旧 pin，使用 36.0.0。没有自编 JNI，无需安装 NDK。将来若引入才考虑 r28c 28.2.13676358 或兼容更新版 |
| Kotlin | KGP 1.4.32、stdlib-jdk7、kotlin-android、kotlin-kapt | 9.5 内置 Kotlin 2.2.10。移除旧插件与 stdlib 强制版本。处理废弃 API、可空性与 JVM 目标。Realm 用同版 legacy-kapt，KSP 仅用于有正式处理器的库。[迁移说明](https://developer.android.com/build/migrate-to-built-in-kotlin) |
| 模块 | Manifest package、applicationId 不同。DataBinding、ViewBinding。release 不混淆 | namespace 用原包，去源 Manifest package，保留 applicationId，显式开启 buildConfig 及两种 Binding。检查非传递 R、第三方资源、合并 Manifest 和 release 打包。暂不同时开启压缩 |
| Realm Java | 10.4.0 插件自动引入 library、Kotlin extensions、annotations 及 processor/transformer | 10.19.0 官方 Java SDK 为验证候选。必须先通过文件与运行门槛。不能把数据库升级隐藏在 AGP 变更里 |

## 隔离验证记录

在仓库外构造无业务入口的 `org.example.probe`。本机 `platforms/android-37.0` 的 source.properties 为 ApiLevel 37.0、Revision 2、PreviewSdkInt 0。按 [Android 17 配置](https://developer.android.com/about/versions/17/setup-sdk) 使用整数 37。Google Maven 与 Maven Central 实际解析并构建，非仅对照版本表。

1. 9.5.3、9.6.0、JDK 21、37/37/36 空工程 assembleDebug 成功。直接应用 realm-android 10.19.0 后在 `debugRealmAccessorsTransformer` 失败，ApplicationExtensionImpl 无法转为 BaseExtension。
2. 兼容试验使用 `-Pandroid.newDsl=false`。AGP 明示它已弃用并将在 10.0 移除。仅用于有退出计划的过渡，不屏蔽警告。内置 Kotlin 配置中仅加入 AGP classpath 不能找到 legacy-kapt，须同时解析 `com.android.tools.build:gradle-kotlin:9.5.3` 或等价插件标记。
3. 原样复制 `models/Event.kt`。依次应用 com.android.application、com.android.legacy-kapt 和 realm-android，显式声明 kapt `io.realm:realm-annotations-processor:10.19.0`。clean assembleDebug 成功，生成 DefaultRealmModule 与 EventRealmProxy，javap 确认变换后 Event 实现 RealmProxyInterface。未打开数据库。
4. 同一试验再启用 buildConfig、ViewBinding、DataBinding、AndroidX，加入下表标星版本，clean assembleDebug 成功，aapt 为 37/37/36。该结果覆盖依赖解析、资源合并、模型处理、Dex 与打包，未包含原项目页面、Google 插件、旧第三方组件或原项目 Binding 表达式。不得当作应用已兼容。若不接受旧 DSL，先评估最小 Realm 插件适配或经过审查的维护版本，保持 API 37，不擅换数据库。

## 依赖处置表

星号代表在扩展样例中一起声明并打包的版本。其他候选需独立验证源代码兼容性、运行行为和解析结果。参考 [AndroidX 发布索引](https://developer.android.com/jetpack/androidx/versions) 和 [Material 1.14.0 发布记录](https://github.com/material-components/material-components-android/releases/tag/1.14.0)。

| 功能 | 现有坐标或版本 | 处置、验证边界 |
|---|---|---|
| 基础 UI | legacy-support-v4 1.0.0、core-ktx 1.3.2 重复、appcompat 1.2.0、constraintlayout 2.0.4、browser 1.3.0 | Core 1.19.1★、AppCompat 1.8.0★、Activity KTX 1.13.0★、Fragment KTX 1.9.1★。先验证资源与 Activity Result，再移除重复和 legacy 聚合。保留 Custom Tabs/布局能力 |
| 状态、导航 | lifecycle-extensions 2.2.0 重复，viewmodel/livedata KTX 2.3.1，navigation fragment/ui KTX 2.3.5，EventBus 3.2.0 | ViewModel KTX 2.11.1★，LiveData 同线验证，两个 Navigation KTX 2.10.2★。去 extensions 前核全导入。保留双图、EventBus 回调及 300 ms 合并，先不引入新状态框架 |
| 后台 | work-runtime-ktx 2.5.0 | 2.12.0★。旧图中 Work 传递引入 Room 2.2.5 与初始化组件，应用未直接使用 Worker 存储日历。验证唯一任务、升级留存和初始化后再替换 FGS |
| 主题与列表 | Material 1.3.0、SlimAdapter 2.1.2、Flexbox 2.0.1、SwitchButton 2.0.3、IndicatorSeekBar 2.1.2 | Material 1.14.0★，先兼容现有主题，Expressive 样式待确认。逐页评估 ListAdapter、MaterialSwitch、Slider，核对 XML 属性和静默设值，不一次删除 |
| 图片和字体 | Glide 4.12.0 / compiler 4.11.0、palette 1.0.0、downloadable-font-list-library 1.0.2 | Glide 用于应用图标，未见 AppGlideModule，先核生成代码，若仍需 compiler 则对齐。字体目录用 BuildConfig.GOOGLE_API_KEY，下载走 GMS。保留内置 Google Sans。阴影独立于 Glide |
| 日历与时间 | providers-android 1.0.1、android.joda 2.10.9 | 先保留实例查询。后续 CalendarContract 与 java.time 需对照全天、重复、跨日、夏令时和相对时间。勿删除现用 Period |
| 偏好与授权 | Kotpref 及 livedata-support 2.13.1、preference-ktx 1.1.1、Dexter 6.2.1 | 优先保留 Kotpref 文件和键，验证 Kotlin 2 编译。逐项迁 Activity Result，保留永久拒绝与回设置恢复 |
| 天气、时区 | Retrofit/converter-gson 2.9.0，Gson 2.8.6，logging-interceptor 4.9.0，NetworkResponseAdapter 4.0.1，协程 Android 1.4.1 | 先稳定响应适配与缓存格式，依赖图核对协程、OkHttp 与 Gson。覆盖错误体、EOF、超时、数字/字符串温度。避免通用请求日志泄漏。仅声明拦截器不代表启用 |
| GMS | fitness 20.0.0、auth 19.0.0、location 18.0.0 | Fit、登录和 ActivityRecognition 是一条链。分开评估服务可用性及接口演进，不能因天气无 GMS 就删除 location。未改数据源 |
| 商店与崩溃 | Billing 和 KTX 3.0.3，google-services 4.3.5、Crashlytics 插件 2.5.2 / SDK 17.4.1 | 旧 SKU 查询、确认和消耗需要专项迁移。Fork 包名下商品可用性未知。按 [Firebase 配置](https://firebase.google.com/docs/crashlytics/get-started?platform=android) 配对新插件和 BOM，先测配置与 release 映射，避免将占位配置发布 |
| 其余 | multidex 2.0.1、Jetifier、JUnit 4.13.2、AndroidX test.ext 1.1.2、Espresso 3.3.0 | min 已大于 21，排除旧 AAR 引用后验证移除 multidex 与 Jetifier。保留 JUnit 基线，分开更新 runner、Espresso 并先编译 androidTest |

建议先记录 debug/release 图与 dependencyInsight，再把版本集中到一个 catalog。镜像仅用于确实缺失的旧坐标，保留可复现访问与校验。避免同时切仓库、插件 DSL、UI、网络序列化。

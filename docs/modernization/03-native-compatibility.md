# 原生库来源与 16 KB 基线

**当前应用未通过。** 没有项目自编 C/C++、.rs、jniLibs、CMake 或 ndk-build 入口。`unzip -lv` 确认原 Debug 的 16 个 .so 全为 Stored，共 25,419,928 字节。用 cmp 对比原 Debug 解包件，并逐项验证重建 Debug 和未签名 Release 与它的库内容相同。产物身份见 [07](07-validation-report.md)。

| 文件 | 已核来源 | 引入链 |
|---|---|---|
| libRSSupport.so | SDK Build Tools 30.0.2，4/4 字节相同 | 支持运行时，目录 renderscript/lib/packaged/ABI |
| librsjni.so | 同目录 4/4 | AGP 的 RenderScript support mode 打包 |
| librsjni_androidx.so | 同目录 4/4 | 同一开关，库名含 AndroidX 不能据此归于某个 UI AAR |
| librealm-jni.so | Gradle 缓存 io.realm:realm-android-library:10.4.0 的 jni/ABI，4/4 | 根插件 realm-gradle-plugin → app 的 realm-android 注入预编译 AAR |

## 原始 Debug 与本次未签名 Release

ZIP 列为库在 ZIP 中的数据起点对 16384 取余，单位字节，0 通过。ELF 列是每个 PT_LOAD 的 p_align 与段数，要求每段 ≥0x4000 且 offset 与 vaddr 对 16 KB 同余。全部检查，包含 32 位 ABI。此项目统一阈值与设备实际支持的 ABI 分开记录。工具为 Build Tools 36.0.0 zipalign、LLVM 14.0.6 llvm-readelf。

| ABI | 库（省略 lib 和 .so） | Debug ZIP | Release ZIP | ELF × 段数 | 同余 |
|---|---|---:|---:|---|---|
| arm64-v8a | RSSupport |12288|4096|0x1000 ×4|是|
| arm64-v8a | realm-jni |4096|12288|0x1000 ×3|否|
| arm64-v8a | rsjni |8192|0|0x10000 ×2|是|
| arm64-v8a | rsjni_androidx |0|8192|0x1000 ×3|是|
| armeabi-v7a | RSSupport |8192|0|0x1000 ×4|是|
| armeabi-v7a | realm-jni |8192|0|0x1000 ×3|否|
| armeabi-v7a | rsjni |12288|4096|0x1000 ×2|否|
| armeabi-v7a | rsjni_androidx |8192|0|0x1000 ×3|是|
| x86 | RSSupport |0|8192|0x1000 ×4|是|
| x86 | realm-jni |8192|0|0x1000 ×3|否|
| x86 | rsjni |12288|4096|0x1000 ×2|否|
| x86 | rsjni_androidx |8192|0|0x1000 ×3|是|
| x86_64 | RSSupport |8192|0|0x1000 ×4|是|
| x86_64 | realm-jni |0|8192|0x1000 ×3|否|
| x86_64 | rsjni |4096|12288|0x1000 ×2|否|
| x86_64 | rsjni_androidx |8192|0|0x1000 ×3|是|

共 48 个 LOAD，46 个低于阈值。仅 arm64 的 librsjni.so 满足 LOAD，恰好在原 Debug ZIP 未对齐。在同一套 ELF 上 ZIP 失败数会随打包布局变化。重新 zipalign 无法修复其余 ELF。

## 两个独立实验与迁移顺序

1. 临时复制全应用，仅移除 `renderscriptSupportModeEnabled true`。旧工具链 Debug 构建和 71 个 JVM 测试通过。剩余四份 Realm 10.4.0，ZIP 仅 x86_64 通过，LOAD 全部失败。此实验区分了支持库与 `android.renderscript.*` 平台 API。
2. [Maven Central 官方 AAR](https://repo.maven.apache.org/maven2/io/realm/realm-android-library/10.19.0/) SHA-256 `2a54afec5cdf79240037707accbf1b964ee06290b83fc1ed1748352d3faebc58`。4 ABI 各 3 个 LOAD 均 0x4000。独立 [API 37 扩展样例](02-dependency-audit.md) 仅含四份该库，ZIP 起点按上表 ABI 顺序为 17235968、25772032、31555584、40763392，zipalign 退出 0，12/12 LOAD 对齐且同余。对照的非官方 jiranlab 10.19.0-agp9.1.1-patch2 只有 arm64-v8a、armeabi-v7a、x86_64，虽 LOAD 为 0x4000，无理由为此切换供应或删 x86。
3. **额外检查 RELRO。** [官方检查指南](https://developer.android.com/16kb-page-size) 还要求关注 GNU_RELRO 后是否同页有可写数据。10.19.0 arm64 RELRO 末端 0x81b000，前一 RW LOAD 结束 0x81a718，下一 RW 从 0x81e720 开始，中间有填充。其余三个 ABI 也为分开的 RW LOAD。末端本身非 16 KB 整倍数，不能单凭 LOAD 宣告最终合规。保留 APK Analyzer 复核和 16 KB 设备写事务为待验项。
4. **正式迁移后清单 Pending。** 目标保留四个 ABI 的兼容 Realm，无 RS。需对最终已签名 Release 重新逐项检查，包含新依赖带来的额外 .so。禁止压缩掩盖、修头、丢 ABI 或依赖兼容模式。

## 图像实现与数据风险

[ImageHelper](../../app/src/main/java/com/tommasoberlose/anotherwidget/helpers/ImageHelper.kt) 的 applyShadow 在 StandardWidget 和 AlignedWidget 生效，针对副行图标和事件翻页图标。普通文字走自己的阴影设置。档 0 隐藏阴影，档 1/2 采用 8/16 dp 对应的模糊尺度，黑色 alpha 系数 0.8/1，箭头再乘 0.6。半径为 min(25 × elevation / 24dp, 25)，输出叠到偏移 (0, 2px)，上一项还会镜像。

先移除支持模式，再独立替换已弃用平台调用。优先以软件 Bitmap 提取 alpha、Canvas 和 BlurMaskFilter/ColorMatrix 实现。模糊核和边界需用基准图校准。保留透明度、原图合成顺序、倍率、裁切和右对齐。RenderEffect 只应用到硬件 View 不能保证离屏 Canvas 或宿主一致。Toolkit 可能带入 JNI，需要重新盘点。[Android 迁移说明](https://developer.android.com/guide/topics/renderscript/migrate)

[Realm Java 变更记录](https://github.com/realm/realm-java/blob/v10.19.0/CHANGELOG.md) 说明 10.4.0 文件格式 v20、10.19.0 为 v23，本地非同步文件有升级路径。模型不变仍可能自动改文件格式，不保证旧版本可读。先经确认再在旧文件副本测试。禁用删库降级、主键与字段不改、升级失败保留原件、回退同时恢复原库与原偏好。若官方运行时或插件无法长期满足，再单独提 Room 方案，保留重复实例、排序、游标与原库，影子表校验后才切读。此处未执行任何迁库。

## 复查命令

~~~sh
APK=/path/to/app-release.apk
"$ANDROID_HOME/build-tools/36.0.0/zipalign" -c -P 16 -v 4 "$APK"
unzip -lv "$APK" 'lib/*'
OUT=$(mktemp -d)
unzip -q "$APK" 'lib/*' -d "$OUT"
find "$OUT/lib" -type f -name '*.so' -print -exec llvm-readelf -lW {} \;
adb shell getconf PAGE_SIZE
~~~

上面为人工检查，记录各命令退出码与全部段，不以最后一条命令代替总判定。CI 应逐段断言并对缺失预期 ABI、解析失败或额外库报警。若发 AAB，另查 bundle 配置及实际下发 splits。运行时须记录 4096 或 16384、系统版本、是否有兼容提示以及冷启动、读写和更新结果。

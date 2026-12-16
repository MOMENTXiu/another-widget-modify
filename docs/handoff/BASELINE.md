# Before · 可复现边界

[manifest.json](../../baseline/manifest.json) 是机器入口。生产树取 1f4004c，测试树取当前被评审的交接提交。前者固定应用，后者可在独立评审后扩展测试。保留完整 Git 历史，浅克隆若无该对象先补足历史。initial-tracked.tsv 保存初始 1081 项 tracked 文件及其旧 blob，tracked.tsv 保存 Before 的 1082 项。reference.py 将两份清单分别与 b8b0a47 和 1f4004c 的 Git 对象逐字节比较，并校验 SHA-256。初始 untracked 宽版 XML 的内容由 1f4004c 固定。忽略项不属于源码快照。

## 工具与复建

需要 JDK 11、Android SDK platform 31、Build Tools 30.0.2 和 36.0.0、Python 3.11+、LLVM 的 llvm-readelf、Git、tar。设置 JAVA_HOME 和 ANDROID_HOME。首次运行前用支持当前 sdkmanager 的 JDK 安装 SDK，再切回 11。在单独 Python 环境安装 Pillow 13.0.0 供图像比对。验证时使用 macOS arm64、Zulu 11、Python 3.15、LLVM 14。Linux CI 的干净远程解析待验证。无需 NDK。

~~~bash
export PATH="$ANDROID_HOME/build-tools/36.0.0:$ANDROID_HOME/platform-tools:$PATH"
export PYTHONDONTWRITEBYTECODE=1
python3 qa/contracts.py
python3 qa/test_gates.py
out=$(mktemp -d)
python3 qa/snapshot.py "$out/reference" --harness
cd "$out/reference"
python3 qa/prepare.py
python3 qa/check.py --policy legacy
~~~

无 --harness 时输出纯 Before，在输出目录用原仓库 qa/prepare.py 后运行 ./gradlew :app:assembleDebug :app:testDebugUnitTest :app:assembleDebugAndroidTest，复现原 71 个 JVM 和 12 个设备测试的编译环境。--harness 仅叠加 qa、spec、baseline、test 和 androidTest，不改变 main。准备脚本使用不可用的占位值，已有配置会拒绝写入。**check.py 会执行 :app:clean，限隔离副本**。已缓存依赖可加 --offline。对候选版本运行时使用候选的干净 checkout，不能用 snapshot 替代候选源码。

[解析图](../../baseline/dependencies.json) 含 buildscript、两变体、JVM 和设备测试的外部模块版本。未封存镜像、依赖字节、SDK 或私钥。旧 Maven 镜像和签名会影响跨机器复现。本机两次复建与 Phase 0 隔离 Debug、unsigned Release 同哈希。原工作区 Debug 另有指纹，未臆断差异来源。原始 APK 留在设备所有者工作区，不复制到 Git。GitHub 工件仅允许合成配置。

## 判定和复核

- PASS 表示确实运行且满足指定断言。KNOWN_FAILURE 表示已登记且有对应证据。REGRESSION 表示出现新差异或门槛失败，先分诊环境与代码。NOT_VERIFIED 表示未完成验证。进程成功表示当前策略没有新增阻断，仍须阅读报告。
- host 产物在 build/quality/report.json、build/quality/*.log、app/build/reports 和 app/build/test-results。核对 [host 实测](../../baseline/host-report.json)。host 中 device 恒为 NOT_VERIFIED，设备证据是单独记录。
- Legacy 要求 Debug、设备包编译和 JVM 成功。按测试名检查缺失、错误、跳过。原生清单要求条目与字节指纹一致，ZIP 失败必须逐条属于对应变体旧集合。新位置失败即使总数下降也阻断。Lint 用严重度、ID、文件、行、消息摘要及出现次数比较。只允许有对应 XML 且明确因 Lint 失败的指定任务。旧 GradleDependency 的最新推荐号会变化，保留依赖身份。未匹配问题输出 unexpected 文件，交由独立审查者判定。
- Modern 通过 --policy modern 显式运行。拒绝旧豁免，要求编译及目标 37、完整构建、测试、无未处理的 Lint 问题和四 ABI ZIP/ELF 达标。当前 CI 镜像配置仍服务旧工程，未来先独立批准新 JDK、SDK 和报告适配，再启用为必需项。此命令不授予发布资格，签名、RELRO、16 KB 无兼容模式、真实升级和 Launcher 仍需验收。
- 独立 APK 入口为 `python3 qa/inspect_apk.py app-release.apk /tmp/aw-release.json --variant release --policy modern`。内部依次执行 zipalign -c -P 16 -v 4 和 llvm-readelf -lW，要求每个 LOAD 的对齐不小于 16384 且地址与偏移同余。可通过 ZIPALIGN、READELF 设置工具路径。 [原始逐库证据](../../baseline/native.json) 的 loads 为对齐值和差值余数。原生库来源与命令细节见 [03](../modernization/03-native-compatibility.md)。

## CI 分层

[quality.yml](../../.github/workflows/quality.yml) 在 PR、main push、手动和每周 UTC 周三 19:32 运行 host。main、手动和定时另起 36、37.0 x86_64 AOSP 一次性模拟器，分别构建 Before 和测试控制升级版。设备步骤不与 host 共用输出目录。工件保留 14 天，包含合成 Debug、test、unsigned APK 和报告。16 KB 镜像、HyperOS、重启和用户交互按 [设备 SOP](DEVICE_SOP.md) 执行。Phase 0.5 收尾已获授权推送 origin/main。[首次远端运行](https://github.com/MOMENTXiu/another-widget-modify/actions/runs/49715949332) 在工具 PATH 处失败，已用绝对路径定位 SDK 工具。远端完整构建和设备结果仍须按修复后运行记录，分支保护与强制评审尚未配置。合并前需维护者在远端要求 host 和独立评审。

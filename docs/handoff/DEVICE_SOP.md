# 设备验证 SOP

## 一次性模拟器

1. 在新的 Git checkout 运行 qa/prepare.py，设置 JAVA_HOME、ANDROID_HOME 与 PATH，安装 Pillow，保留 Before 对象。仅用空白无账号的 AVD，不用日常设备。脚本会关网络、改显示、注册测试 host、切换 READ_CALENDAR，并在准备升级夹具前清空自己新装的应用。已安装包的设备会被拒绝。拒绝时另建 AVD。
2. 可选镜像为 system-images;android-36;default;arm64-v8a、system-images;android-37.0;default;arm64-v8a 及 system-images;android-37.0;google_apis_ps16k;arm64-v8a。Linux 使用可用的 x86_64 对应版本。固定英文、Etc/UTC、1080×1920、420dpi、字体 1、浅色。使用 SDK 管理器创建 AVD。若本地仅手动展开镜像，API 37 要确认 vendor.img 挂载，首次启动找不到 super 时先检查镜像和 vendor 路径。
3. 明确设置 ANDROID_SERIAL。命令示例中 AVD 名和端口需对应实际新设备。检查 getconf PAGE_SIZE 的数值，不能按镜像名称判定。

~~~bash
export ANDROID_SERIAL=emulator-5554
adb -s "$ANDROID_SERIAL" shell getprop ro.build.fingerprint
adb -s "$ANDROID_SERIAL" shell getconf PAGE_SIZE
bash qa/device.sh
~~~

4. 该入口在临时目录构建 139。在当前隔离 checkout 生成 test APK 和同代码 140 控制包。独立执行可用 `python3 qa/runtime.py emulator-5554 BEFORE.apk TEST.apk CONTROL.apk build/device-new`，随后 `python3 qa/visual.py build/device-new`。输出目录必须不存在。后续候选使用同签名更高版本并重新评审旧断言，不能强制改正式版本号。140 控制包不得发布。
5. 主套件 21 项，系统读取权限另跑授予、撤销两次。upgradeFixture 分 seed、verify、reopen 三次进程调用。检查每个 instrumentation 状态码和名称，不能只看 adb 退出码。先写合成数据再 install -r，期间不可卸载或清数据。启动遇兼容警告时保存截图并记录历史失败，仅确认当次 OK。若无法识别弹窗，保留现场并按未验证处理。禁止关闭检测。
6. 读取 runtime.json、visual.json、suite.txt、launch.txt 和 PNG。相同构建指纹所有 RGBA 通道严格一致。不同指纹尺寸须相同、非空，最大通道平均差 ≤2/255，任意通道差大于 24 的像素 ≤2.5%。该工程阈值需随设备证据独立复审。每日日期、状态栏、权限及配置页截图不参与相似度门槛。

## 实体桌面与缺口

只使用获授权的独立测试环境。每条记录设备 build、页大小、应用哈希、签名是否一致、网格、Launcher 版本、系统语言/时区、初始状态、操作、期望、实测、状态、证据和操作人。截图须脱敏。

| 验证包 | 操作和通过标准 |
|---|---|
| AOSP 与 HyperOS | 4×1、5×1 先后添加，反序重做，选择器返回与取消，缩放，五列放置，点背景与每个热点。ID 不串用，移除一个仍可刷新另一个。实拍记录格数差异 |
| 生命周期 | 两个实例下改设置，杀进程后重新打开、重启、解锁、时区变化、进出节电。对照 Job 1005、天气和位置闹钟及刷新日志，无重复调度或数据丢失 |
| 权限和数据 | 使用合成日历、位置、通知和媒体，授权→撤权→永久拒绝→恢复，比较开关、旧内容、缓存和任务。离线、错误主机、时区和跨日按场景表操作，不调用个人服务 |
| 外观 | 浅深色、RTL、200% 字体、边缘裁切、点击区、时钟、图标阴影、字体下载失败。旧应用无动态色实施，后续设计单独验收 |
| 数据升级 | 先确认同签名及可回退副本，再覆盖安装。逐字段、设置、备份 JSON、绑定 ID 和重启状态比较。无可恢复副本或无授权则 NOT_VERIFIED |
| 发布与 16 KB | 最终签名 APK 独立运行 inspect_apk，检查 RELRO，实测 16384、无兼容模式和提示，再验证冷启动、数据库写入、覆盖与桌面刷新。存在兼容模式只能记录降级行为 |

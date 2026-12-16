# 项目状态

| 对象 | 状态 |
|---|---|
| Phase 0 | `b8b0a47`，八份历史审计，保留原始时间语境 |
| Before | `1f4004c`，独立 WIP 参考基线（`compile 31 / target 30 / min 23`，`139 / 2.3.4-hikamod.1`），[逐文件 Git blob](../../baseline/tracked.tsv) |
| 现役主干 | `2026-12-16`，`main` = `c33254a`，tag `v2.3.5-hikamod.1`（`versionCode 140`），已完成 M1–M3 现代化重构与真机调试并推送 `origin/main` |
| 构建与平台 | 单模块 `:app`，`applicationId` `cc.hikamous.anotherwidget`，`namespace` `com.tommasoberlose.anotherwidget`，`compileSdk 37 / targetSdk 37 / minSdk 36`，Gradle 9.6.0 / AGP 9.5.3 / JDK 21 / Kotlin 2.2.10 / KSP 2.3.15 |
| 原生与数据 | Room 2.8.5 替换 Realm（保留旧文件原件），纯软件 `BlurMaskFilter` 替换 RenderScript；0 历史 Realm/RS `.so`，Android 17 真机实测 `pageSizeCompat=0` |
| UI 与测试 | 桌面保持 `RemoteViews`（双 Provider），配置页为 Jetpack Compose Material 3 Expressive（含首页与外观页实时微件预览、EN/zh-CN/zh-TW 三语与 4 项运行时权限流）；129 项 JVM 单测通过、`lintVitalRelease` 0 Fatal |

已保留上游分叉以来的 QWeather、独立位置检查、备份及诊断。原始 workspace Debug 是忽略目录中的文件，指纹见 native.json，不进 Git。不得把本地 Debug、控制包或 unsigned 文件分发为正式版本。没有新增 tag。Phase 0.5 收尾已获用户授权向 origin/main 推送，远端 CI 结果仍待实际运行确认。

构建环境、依赖与现有仓库源风险见 [依赖审计](../modernization/02-dependency-audit.md)。初次审计的设备缺口由 [本轮记录](VALIDATION.md) 补充。工作台真实设备只读取平台、页大小及包存在性，未进行安装或读取用户数据。

# 项目状态

| 对象 | 状态 |
|---|---|
| Phase 0 | b8b0a47，八份审计，描述当时工作树。保留其原始时间语境 |
| 开始时 | main 比 origin/main 领先 1，1081 tracked，10 modified，0 staged，1 untracked。完整差异路径见 [initial-status](../../baseline/initial-status.txt)。原始 1081 项 tracked 清单见 [initial-tracked](../../baseline/initial-tracked.tsv)，由 Phase 0 提交逐项校验 |
| Before | 1f4004c 独立 WIP。README、compile 31、Manifest、IntentHelper、MainActivity、三个 Widget 源文件、strings 及两个 provider XML。1082 tracked，零未提交。 [逐文件 Git blob](../../baseline/tracked.tsv) |
| 工程证据 | [manifest](../../baseline/manifest.json) 记录完整 Git tree、依赖、APK、测试和验证状态。Phase 0.5 不能回填到 Before 本身 |
| 进程 | 单模块 :app。APK 身份 cc.hikamous.anotherwidget，源码 com.tommasoberlose.anotherwidget，版本 139 / 2.3.4-hikamod.1。调试与正式签名不应混用 |

已保留上游分叉以来的 QWeather、独立位置检查、备份及诊断。原始 workspace Debug 是忽略目录中的文件，指纹见 native.json，不进 Git。不得把本地 Debug、控制包或 unsigned 文件分发为正式版本。没有新增 tag。Phase 0.5 收尾已获用户授权向 origin/main 推送，远端 CI 结果仍待实际运行确认。

构建环境、依赖与现有仓库源风险见 [依赖审计](../modernization/02-dependency-audit.md)。初次审计的设备缺口由 [本轮记录](VALIDATION.md) 补充。工作台真实设备只读取平台、页大小及包存在性，未进行安装或读取用户数据。

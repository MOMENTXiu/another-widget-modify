# Another Widget · Agent 入口

自维护 Fork（`cc.hikamous.anotherwidget`，`compileSdk 37 / targetSdk 37 / minSdk 36`，Gradle 9.6 / AGP 9.5.3 / JDK 21 / Kotlin 2.2 / Room / Jetpack Compose M3 Expressive，桌面保持 `RemoteViews`）。深入文档见 [交接索引](docs/handoff/README.md)、[四层架构蓝图](docs/handoff/CLIENT_ARCHITECTURE_BLUEPRINT.md)、[产品契约](spec/README.md) 与 [约束](docs/handoff/CONSTRAINTS.md)。

1. **Git 与协作**：开始前运行 `git status -sb`、`git log -3 --oneline`。保留工作树中的他人变更，不重置、覆盖或自动暂存。按独立分支或 worktree 推进，显式列出提交路径；未经用户明确授权禁止推送。
2. **红线与兼容边界**：Before 历史基线固定为 `1f4004c811df2620b3ce039d3798f3682c22b887`。保留 `MainWidget`（4×1）、`WideWidget`（5×1）与 `receivers.NotificationListener` 的 FQCN、117 项 `Preferences` 键类型、应用身份与签名连续性；禁止删除磁盘旧 Realm 文件，禁止直接篡改 `baseline/`、`spec/` 或 `qa/` 历史断言来让实现通过。
3. **四层架构与 Kotlin 2.2 踩坑红线**：UI/ViewModel 禁止直接读写 `global.Preferences`（经 `SettingsRepository` 写锁与 `weatherConfigGeneration`）；异步操作禁止使用 `GlobalScope`、禁止吞掉 `CancellationException`；所有 Compose 文案必须写入 `values` / `values-zh-rCN` / `values-zh-rTW` 三套 `strings.xml`；遗留 `SlimAdapter.register` 必须使用显式 `object : SlimInjector<T>`（禁止 SAM lambda）；`Preferences.xml` 保持排除出 Android Auto Backup。
4. **构建、验证与安全**：使用 JDK 21 运行 `JAVA_HOME=/opt/homebrew/opt/openjdk@21 ./gradlew assembleDebug testDebugUnitTest assembleRelease --console=plain`、`python3 -B qa/contracts.py` 与 `zipalign -c -P 16 -v 4`。禁止未经用户明确授权对真机执行 `uninstall` / `pm clear` 破坏性命令；不得读取、打印或上传真实凭据、账户、定位、日历或签名。
5. **交付汇报**：里程碑变更建议经 Codex Headless（`gpt-6.3-astra`, `high`）独立审查；报告必须包含代码差异、测试命令、证据路径、状态与未覆盖范围。

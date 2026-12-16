# 问题与风险账本

仅有对应机器证据的失败纳入 Legacy 允许集。以下风险并不授予任何新的豁免。

| ID | 状态 | 证据与影响 | 解除条件 |
|---|---|---|---|
| K01 Release | KNOWN_FAILURE | 43 ExtraTranslation、5 MissingDefaultResource，lintVitalRelease 失败。生成 unsigned 仍不可发布 | 审核实际用途后单独修资源，完整构建和 Lint 通过 |
| K02 Debug Lint | KNOWN_FAILURE | Fatal 53、Error 90，含 CustomFontActivity 分析器内部错误 2。警告随离线元数据及缓存变化 | 逐个指纹比对。修复分析器后重测全量 |
| K03 16 KB | KNOWN_FAILURE | 16 个库中 15 个 ELF 不合格。新旧调试包 ZIP 13 处，unsigned 8 处。API 37 实际出现兼容弹窗 | 全 ABI、最终签名包检查和无兼容模式的设备验证 |
| K04 数据 | NOT_VERIFIED | Realm 删库回退、格式升级与重复事件游标风险。JSON 不携带数据库 | 先授权，再做跨版副本验证、失败回退及重复实例检查 |
| K05 字体 | KNOWN_FAILURE | 旧程序冷启动校正大字号，备份不接受时钟 16、字体 0，下载查询串不导出。现有测试刻画这些差异 | 产品确定新边界，独立审查迁移和测试 |
| K06 调度 | NOT_VERIFIED | 日历时间基准、alarm 撤销、位置与天气开关不同步、进程死亡、后台 FGS | 固定时钟和系统调度证据，重启前后比对 |
| K07 来源与候选 | NOT_VERIFIED | 同区刷新、首定位、过期天气、撤权后缓存、夜间问候、包名子串和低电分支 | 分领域复现、确认期望、单独红绿测试 |
| K08 平台 | NOT_VERIFIED | target 30 无法代表 target 37。PendingIntent、exported、通知、精确闹钟、位置资格、窗口及位图预算 | 授权后按 [平台矩阵](../modernization/06-migration-plan.md) 验证 |
| K09 发布链 | NOT_VERIFIED | 仓库镜像、旧插件和 SDK 元数据、无真实签名及第三方服务配置。CI 远程未执行 | 独立干净 Runner 上复核。真实配置另行授权，不上传密钥 |

具体源码依据见 [架构](../modernization/01-architecture-audit.md)、[Native](../modernization/03-native-compatibility.md) 和 [UI 清单](../modernization/04-ui-semantic-inventory.md)。不允许根据此表直接更改规则。

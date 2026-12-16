# 设置字典 v1

[settings.tsv](settings.tsv) 采用 UTF-8、制表符分隔、无引号转义。空 default 为真正的空字符串。ID 从 AW-001 到 AW-117，分配后不可按行号重排、重用或因属性改名而改变。退役保留 ID 与迁移记录。新增项先提独立契约变更。

| 列 | 读取规则 |
|---|---|
| id、property、key | 规格身份、旧 JSON 字段名/属性名、Preferences.xml 中实际键。三者独立 |
| type、default、domain | 存储类型、声明初值、正常输入或观察到的状态域。string/int 等无细分域仅表示存储类型，没有推定额外业务校验 |
| backup、restore | included 进入自动与手动导出，manual 仅手动，excluded 不参与。恢复域独立于 UI 输入域 |
| meaning、condition、related | 用户或内部语义、典型生效前提、相关稳定 ID。开关本身可改变前提，不代表关闭时删除从属项 |
| runtime、widget | 状态转移、读取方式及对桌面的直接或间接影响。O 与 D 的差异按问题清单处理 |
| acceptance | SET 的逐键自动化 + [验收表](ACCEPTANCE.md) 的领域场景。没有逐键验证所有视觉及后台组合 |
| scope、persistence、classification、declaration | O 全局作用域，I Kotpref 同步持久化与原始声明。缓存、密钥、历史摘要都不是独立 UI 选项。声明供 Legacy 静态检测 |

## 编码约定

- locale 由设备地区计算。US、LR、MM、GB 为 F，其余 C。系统主题声明 -1，暗色相关键与常规键独立。
- range 为闭区间。int 拒绝小数，float 接受区间内数字。theme 允许 -1、0、1、2。unit 只接受 C、F。boolean 拒绝字符串。
- text:N 为 UTF-16 长度上限。coord:N 需要可解析的十进制字符串，范围为正负 N，空串不通过。alpha 两位十六进制。color 带井号且 3、6 或 8 位十六进制。校验通过不保证任意格式都能正确绘制。
- O 字号声明 26、18、90。D 每次启动主行大于 36 写为 32，副行大于 28 写为 24，时钟大于 50 写为 32。UI 与备份边界见 AW-066 至 AW-068。D 字体 0 可选却无法还原，3 实为选择动作。不得把这些偏差提升为 C。
- 权限属于系统。切换安装环境时需要重新判断。未保存的测试连接、搜索词、位置权限、Launcher 分配的 ID、进程内滚动位置均无独立设置 ID。

---
name: java-messaging
license: MIT
description: >-
  设计、实现和审查 Java 消息发布、消费与协议演进，处理确认、顺序、重试、死信和恢复。
  适用于 Kafka、RabbitMQ、RocketMQ、Redis Streams 及消息通用契约。普通 Redis 缓存不触发。
---

# Java 消息通信

确认实际 broker、客户端版本、生产或消费角色、消息契约和可靠性要求。遵循项目已确认的分层、资源登记、事务和恢复方案。

## 执行顺序

根入口负责一次规划。读完所有命中的 `SKILL.md`，专项共用根会话，不另起计划。按**对象、操作、影响**选择事实，含新增、修改、删除、复用和存量审查。只阅读背景不触发改造。仅审查时不修改项目。

1. 从项目根用 JDK 17+ 运行 `java "-Dfile.encoding=UTF-8" "<入口目录>/scripts/Rules.java" plan --facts "逗号分隔的事实"`。只激活已确认事实对应的专项，不确定的事实用 `--list` 核对。先比对用户要求、项目决策、模块、调用链和返回的候选。候选仅作线索，依赖存在不等于使用。后续操作沿用根入口脚本，加 `--session "<SESSION 路径>"`，串行执行。`plan --facts ...` 增量补充确认的事实，`--details` 看来源。
2. 用 `read` 依次取分析、模型、设计、编码、验证、部署中的命中项。按宿主可显示的字符数用 `--limit` 控制每页预算，默认 4800，单条正文不拆。当前页正文完整进入上下文后，下一次 `read --ack 回执` 确认并取下页。`NEXT record` 后用 `read --ack 回执` 确认末页。回执表示已读，不表示通过。截断时不确认，重读本页。只在当前阶段齐全后实施该批。压缩后用 `read --again ID` 恢复。检索、摘要、转存不能替代正文。
3. 源码先查签名和调用方，再读相关方法、契约和上下文。复用未变化的内容与证据，长日志只取汇总和异常。范围变化或交付前执行 `plan --session "<路径>"`，核对真实差异、未跟踪和删除文件、受影响的调用方。补事实和漏读项，快照或计划变化会清空验收状态，保留已确认且内容相同的正文。复用有依据的未受影响证据，重验受影响项，最后集中记录。

## 本地规则

声明实际产品 `kafka,rabbit,rocket,streams`，其他消息产品用 `mq`。按职责加 `first,setup,topology,contract,producer,consumer,offset,transaction,recovery,retry,replay,dead-letter,capacity`。首次接入 `first` 包含通用和产品全部规则，已有通道不扩展到未改的另一端。Redis Streams 首接或改变连接、持久化、淘汰、容量时另匹配数据访问。
- 分开验证生产确认、业务完成和可靠终止。未列产品按真实协议核对确认、持久性和恢复契约。

[kafka](references/kafka.md) · [messaging](references/messaging.md) · [rabbitmq](references/rabbitmq.md) · [redis-streams](references/redis-streams.md) · [rocketmq](references/rocketmq.md)

## 按需加载其他 Skill

| 目标 Skill | 加载条件 |
| --- | --- |
| `java-coding-conventions` | 设计、变更或审查手写 Java、测试、异常契约、Spring 装配、YML、XML 或工具库。仅阅读源码、运行已有检查不触发 |
| `java-data-access` | 设计、修改或审查去重表、Outbox 存取、SQL 或缓存操作。首次接入 Redis Streams 或调整 Redis 连接、持久化、淘汰及容量策略。单查 XACK 时无需加载 |

从可用清单按完整名称定位。非同级安装用 `plan --with "专项目录"` 指定，多项用系统路径分隔符。缺失时列出名称、用途和受阻步骤，提示复制对应完整目录并重新加载。继续独立部分，不自行安装。只审查既有契约的调用不触发对端实现检查。

## 验收与交付

使用根会话，按相同证据分组执行 `record --ids "ID,ID" --status PASSED --via semantic,检查项 --evidence "位置、命令和结论"`。可用 `"@阶段名"` 表示整阶段，仅限证据确实覆盖全组。按计划的 via 逐项验证，`semantic` 代表人工语义审查。缺证用 `UNVERIFIED`，违规用 `FAILED`，不适用用 `NOT_APPLICABLE` 并给依据。多组共用 `record --batch "<会话目录中的 UTF-8 文件>"`，每行以空格分隔 `ID列表 状态 via列表 证据`，最后一列可含空格。复验覆盖旧结论加 `--replace`。
交付前执行 `report --session "<路径>"`。合并报告一次，列实际范围、已读 Skill 与规则组、五种状态数量、关键证据和缺口。未读、待执行、失败、缺失或未验证均不得声称全部通过。会话记录仅在临时目录。
无 JDK 或无法运行脚本时按规则旁的 `on` 和 `needs` 手工取同一正文，在会话内记录结果，明确自动检查未运行。逗号表示任一，`+` 表示同时，`*` 表示该 Skill 必选。正文不可读则暂停对应步骤。

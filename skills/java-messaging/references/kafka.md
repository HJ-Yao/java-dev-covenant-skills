# Kafka

## KAFKA-001：依赖、配置和生命周期
<!-- rule id=KAFKA-001 phase=design on=kafka+setup,kafka+offset,kafka+first,kafka+consumer,kafka+recovery,kafka+retry needs=MSG-001 -->

选用与项目 Spring Boot 和 broker 兼容的 Spring Kafka/客户端，版本集中管理。

生产端装配生产客户端与发送能力。消费端定制消费工厂、容器、订阅和确认策略，分别绑定实际需要的参数。

| 配置范围 | 必须确定 |
| --- | --- |
| 集群 | bootstrap、认证/TLS、连接及请求超时 |
| Topic | 分区、复制与可靠性策略、保留、消息大小 |
| 生产 | key、acks、幂等/事务模式、发送总预算、失败结果 |
| 消费 | group、offset 初始策略、提交模式、并发、单批量、poll 时间预算 |
| 恢复 | 重试、终止主题、权限、保留和重放 |

客户端与容器由 Spring 统一管理，不为每个请求创建 Consumer/Producer。停止时关闭消费并处理或安全保留未完成记录。

## KAFKA-002：生产确认
<!-- rule id=KAFKA-002 phase=code on=kafka+producer,kafka+first needs=MSG-001 -->

同步/异步发送均必须处理完成结果和有界超时，不丢弃 Future。调用方法返回不代表 broker 已接受，确认未知时按消息身份恢复。

生产可靠性依据 acks、复制、最小同步副本及 broker 配置联合确定。开启 producer 幂等不代表业务数据库副作用幂等。

同一业务实体的有序消息使用稳定分区 key；改变分区数量或 key 算法时分析顺序迁移，不能假设历史和新流量总在同一分区。

## KAFKA-003：offset、异常和事务
<!-- rule id=KAFKA-003 phase=code on=kafka+consumer,kafka+retry,kafka+recovery,kafka+transaction,kafka+first needs=MSG-001 -->

由应用容器控制提交时关闭客户端自动提交，明确实际 AckMode 与错误处理器。单条记录仅在业务成功、已验证重复成功，或永久失败已可靠终止处理成功后，才具备完成交付的资格。最后一种情况推进消费进度，不等于业务成功。

- 手动确认在业务提交后执行。消费会话和提交操作遵循客户端线程约束。
- record/batch 模式说明失败记录、已处理记录和未处理记录的提交及重放范围。
- 单批处理与重试总耗时必须满足 poll/心跳及再均衡要求；超过预算采用受管理的暂停或恢复机制。
- 终止处理失败不能提交该记录；记录模式明确 commitRecovered 等实际配置，事务模式确保恢复投递和 offset 处于所声明的 Kafka 事务，不能只调用恢复函数后假设可靠。
- offset 是分区消费进度：批次中存在尚未可靠完成的较早记录时，不提交跨过它的后续进度。异步处理、批次错误和部分恢复必须验证缺口与重放范围。
- 非阻塞重试主题可能破坏顺序；严格业务顺序选择明确阻塞/版本保护策略并验证。
- 分区再分配时不能继续提交已经失去所有权的处理结果。

Kafka 事务用于所声明的 Kafka 资源范围；与数据库事务同步存在提交先后及失败窗口，不称为两资源自动原子事务。数据库可靠副作用采用项目已确定的一致性方案。

启用 Kafka 事务时，每个运行实例的事务身份满足客户端隔离要求，读取事务结果时明确隔离级别。不要将 Exactly Once 扩展解释为外部 HTTP 或数据库执行恰好一次。

## KAFKA-004：验证和观测
<!-- rule id=KAFKA-004 phase=test on=kafka needs=MSG-001 check=tests -->

验证发送失败、确认超时、重复、分区顺序、批次部分失败、业务提交后崩溃、再均衡、毒消息、终止主题不可用和重放。

监控 lag、消费耗时、再均衡、发送错误、重试与终止积压；不要把每个 messageId 放入指标标签。测试容器实际配置，不只调用注解方法。

## 参考

- [Spring Kafka 消费容器](https://docs.spring.io/spring-kafka/reference/kafka/receiving-messages/message-listener-container.html)
- [Spring Kafka 事务](https://docs.spring.io/spring-kafka/reference/kafka/transactions.html)

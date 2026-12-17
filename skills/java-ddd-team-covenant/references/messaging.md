# 消息契约与中间件

## 目录

| 任务 | 章节 |
| --- | --- |
| 公共契约 | [入口与类型](#msg-001入口与类型) · [协议和路由](#msg-002协议和路由) · [生产与可靠投递](#msg-003生产与可靠投递) · [消费和确认](#msg-004消费和确认) · [重试、顺序与恢复](#msg-005重试顺序与恢复) · [验证](#msg-006验证) |
| Kafka | [依赖、配置和生命周期](#kafka-001依赖配置和生命周期) · [生产确认](#kafka-002生产确认) · [offset、异常和事务](#kafka-003offset异常和事务) · [验证和观测](#kafka-004验证和观测) |
| RabbitMQ | [拓扑与依赖](#rabbit-001拓扑与依赖) · [生产成功条件](#rabbit-002生产成功条件) · [消费、ACK 与重试](#rabbit-003消费ack-与重试) · [验证和观测](#rabbit-004验证和观测) |
| RocketMQ | [客户端与协议选择](#rocket-001客户端与协议选择) · [Topic、Group 和投递](#rocket-002topicgroup-和投递) · [消费、顺序和重试](#rocket-003消费顺序和重试) · [事务消息](#rocket-004事务消息) · [验证和观测](#rocket-005验证和观测) |
| Redis Streams | [接入与数据职责](#stream-001接入与数据职责) · [消费和确认](#stream-002消费和确认) · [Pending、接管和终止](#stream-003pending接管和终止) · [容量与连接](#stream-004容量与连接) · [验证和观测](#stream-005验证和观测) |

## MSG-001：入口与类型

**条件**：任何 MQ 发布、消费、重放或协议变更。按[目录](#目录)同时读取所用 broker 与本次操作对应的章节，不将四种 broker 的确认 API 混用。

| 处理职责 | 类名与位置 | 调用边界 |
| --- | --- | --- |
| 接收 MQ 消息并执行业务用例 | `trigger.listener.<broker>.<context>.XxxConsumer` | 转换消息输入、调用 case，按 broker 契约确认或重试 |
| 响应连接、会话或客户端生命周期变化，仅维护技术状态 | 对应 infrastructure 技术组件内的 `XxxListener` | 操作所属客户端和技术状态，不直接调用 case |
| 技术通知需要触发业务用例 | `trigger.listener.<technology>.<context>.XxxListener`，technology 使用对应技术组件名 | 按 CFG-001 注册订阅关系，监听入口调用 case |

框架要求实现 Listener 接口时，MQ 业务消费类仍使用 `XxxConsumer`。同一次业务消费由一个入口类完成，不再增加只转发的 Listener 包装。

仅维护技术状态的连接或会话回调优先在既有组件注册；仅在框架要求独立类型/具名 Bean、同一实现至少两处注册，或需独立维护状态/资源/生命周期时，创建 infrastructure 内的技术 Listener。技术通知需要调用业务用例时，创建或扩展 trigger 对应的 Listener，按 CFG-001 通过已有框架回调或事件契约连接订阅与入口，不要求另有独立生命周期或跨回调状态。

业务消息发布实现归 `infrastructure.adapter.<context>.port`，通用 broker 技术实现归所属 component 技术包。Redis Streams 默认在 `infrastructure.component.redis` 平铺，只有满足 ARCH-008 的独立子能力边界时才拆 stream 子包，不为一组 Streams 类自动增加层级。业务通过明确的领域契约或可靠任务间接使用。生产端业务决定发生什么、是否需要通知，技术发送器处理序列化、路由、确认和失败，不做领域判断。

| 类型 | 归属 |
| --- | --- |
| 内部领域事实 | `domain.<context>.event` |
| 需要独立表示的本服务对外消息传输结构 | infrastructure 的消息发布适配内部 |
| 第三方入站消息 | 有需要反序列化的独立协议结构时放入对应消费包的 `message` 子包 |
| broker Record、Message、Channel、Acknowledgment | 入站协议必需的类型允许在 trigger 消费入口解析及确认，出站类型归 infrastructure；两者均不进入 case/domain |

Consumer 先解析协议和消息、完成接口契约级基础校验，再将业务值映射为内部输入调用 case；业务规则由 domain 判断。确认句柄和消费会话留在入口，按结果执行 broker 确认/重试/终止；不放入 Command，不为隔离入口框架对象增设中转 DTO，不在 Consumer 中访问 DAO。

不序列化完整聚合，不因使用 MQ 就默认建立共享事件基类。消息信封使用项目已有协议或明确字段，不为封装而再包多层相同对象。

## MSG-002：协议和路由

每类消息定义 messageId、业务标识、事件类型、协议版本、发生时间、生产者、消费者、路由及失败语义。trace 和必要关联信息按契约传播，不把凭证放入消息。

明确字段必填、空值、金额/数量单位、时间格式与时区、标识序列化、未知字段和未知枚举行为。稳定协议演进优先兼容新增；删除、重解释字段或改变类型需消费者迁移顺序。

同一事实重试保留 messageId，不能每次换 ID 绕过去重。不同事实不能复用同一 messageId。业务顺序按业务实体键定义，不用全局顺序代替建模。

Topic、Exchange、Queue、Group、Tag、routing key、binding key 按[资源管理](resource-management.md)登记并集中定义，区分名称生成、配置来源和实际拓扑声明。领域不接收任意目标地址作为业务参数。

## MSG-003：生产与可靠投递

**执行**：区分“本地调用返回”“broker 接受”“可路由”“持久化条件满足”“消费者业务成功”，不能统一称为已处理。

可靠通知先按 [TX-001](consistency-and-errors.md#tx-001事务归属) 选择唯一主方案：无既定替代方案时默认 Outbox；已验证的事务消息/事务日志投递可替代，不自动叠加两套。Outbox 的本地业务与待发记录同事务，发布任务按 broker 成功语义推进；其他方案使用各自持久事实和恢复。提交后回调、进程内事件或单次异步发送不具有崩溃恢复保证。

确认丢失产生重复时由幂等消化，不通过删除任务掩盖未知结果。批量发送逐项判断失败。任务有扫描、抢占/租约、重试次数、下一执行时间、终止和人工重放机制。

Outbox 补发与重试归消息发布组件，复用已有发送、确认和存储能力，不重复执行业务操作。采用 XXL-JOB 触发纯技术恢复时，入口与调用链执行 [JOB-005](scheduling-and-coordination.md#job-005纯技术恢复调度)。

同一发送契约已有至少两种 broker 实现且调用方需要替换时，提取共有投递接口。接口契约须明确每种实现的确认和顺序保证。

## MSG-004：消费和确认

按顺序执行：解析与协议校验、建立上下文、转内部输入、调用 case、按结果确认/重试/终止、清理上下文。

| 结果 | 行为 |
| --- | --- |
| 业务成功或已验证重复成功 | 按 broker 契约确认 |
| 可恢复暂时失败 | 不标业务成功，进入有界重试 |
| 永久协议/业务失败 | 可靠记录失败事实或交付到已验证终止机制后结束本次交付 |
| 结果未知 | 保留待确认/恢复状态，不伪装成功 |

去重和本地业务写入处于共同原子边界。涉及外部副作用用稳定请求号及确认机制。不能先标已消费再执行业务，也不能只凭日志记录失败就 ACK。

去重作用域包含消费者业务职责，不能用一条全局 messageId 成功记录阻止同事实的其他独立订阅者。可靠终止记录与业务执行成功分别保存；修复后人工重放保留原事实身份，通过授权重试状态推进，不因曾经终止就一律跳过，也不更换 ID 绕过已完成副作用。

同步消费默认让容器在处理完成后确认。客户端协议或已确定的异步交接要求手动确认时，遵循对应 broker 的线程、提交及重放约束。捕获永久失败后，仅在可靠终止处理成功时向容器报告本次交付完成。

## MSG-005：重试、顺序与恢复

重试有分类、次数、退避、容量和最终出口；非法消息不无限重试。退避不得阻塞关键心跳到导致反复失去消费资格。

重试队列、并发或分区切换可能破坏顺序。严格顺序场景采用已定义顺序机制或版本拒绝陈旧写；死信移出后继续处理下一条的业务影响必须明确。

失败存储有保留、查询、权限、重放和审计。重放保留原始事实身份及必要版本，不默认生成新业务请求。恢复过程不无限批量冲击生产依赖。

监控发送失败、确认超时、消费失败、积压、重试耗尽与最老未处理消息年龄。日志记录标识和恢复动作，不打印整个载荷。

## MSG-006：验证

至少演练本次涉及的：重复、业务提交前崩溃、提交后确认前崩溃、生产确认丢失、非法消息、耗尽、乱序、消费者离线、重放和协议升级。

验证真实 broker 配置和客户端容器行为；只调用 Consumer 单元测试不证明 broker ACK、持久化或死信生效。

## KAFKA-001：依赖、配置和生命周期

选用与项目 Spring Boot 和 broker 兼容的 Spring Kafka/客户端，版本集中管理。

infrastructure.config 装配生产客户端及发送能力；消费工厂、容器、订阅和确认定制归 trigger.listener.kafka.config，自有属性归 trigger.listener.kafka.config.property。共同连接参数与资源名称使用统一配置，按 CFG-001 复用自动配置，不为两端复制整套参数。通用技术实现位于 infrastructure.component.kafka，业务消息映射归对应 adapter.<context>.port；`trigger.listener.kafka.<context>.XxxConsumer` 接收入站消息并调用 case。

| 配置范围 | 必须确定 |
| --- | --- |
| 集群 | bootstrap、认证/TLS、连接及请求超时 |
| Topic | 分区、复制与可靠性策略、保留、消息大小 |
| 生产 | key、acks、幂等/事务模式、发送总预算、失败结果 |
| 消费 | group、offset 初始策略、提交模式、并发、单批量、poll 时间预算 |
| 恢复 | 重试、终止主题、权限、保留和重放 |

客户端与容器由 Spring 统一管理，不为每个请求创建 Consumer/Producer。停止时关闭消费并处理或安全保留未完成记录。

## KAFKA-002：生产确认

同步/异步发送均必须处理完成结果和有界超时，不丢弃 Future。调用方法返回不代表 broker 已接受，确认未知时按消息身份恢复。

生产可靠性依据 acks、复制、最小同步副本及 broker 配置联合确定。开启 producer 幂等不代表业务数据库副作用幂等。

同一业务实体的有序消息使用稳定分区 key；改变分区数量或 key 算法时分析顺序迁移，不能假设历史和新流量总在同一分区。

## KAFKA-003：offset、异常和事务

由应用容器控制提交时关闭客户端自动提交，明确实际 AckMode 与错误处理器。单条记录仅在业务成功、已验证重复成功，或永久失败已可靠终止处理成功后，才具备完成交付的资格。最后一种情况推进消费进度，不等于业务成功。

- 手动确认在业务提交后执行。消费会话和提交操作遵循客户端线程约束。
- record/batch 模式说明失败记录、已处理记录和未处理记录的提交及重放范围。
- 单批处理与重试总耗时必须满足 poll/心跳及再均衡要求；超过预算采用受管理的暂停或恢复机制。
- 终止处理失败不能提交该记录；记录模式明确 commitRecovered 等实际配置，事务模式确保恢复投递和 offset 处于所声明的 Kafka 事务，不能只调用恢复函数后假设可靠。
- offset 是分区消费进度：批次中存在尚未可靠完成的较早记录时，不提交跨过它的后续进度。异步处理、批次错误和部分恢复必须验证缺口与重放范围。
- 非阻塞重试主题可能破坏顺序；严格业务顺序选择明确阻塞/版本保护策略并验证。
- 分区再分配时不能继续提交已经失去所有权的处理结果。

Kafka 事务用于所声明的 Kafka 资源范围；与数据库事务同步存在提交先后及失败窗口，不称为两资源自动原子事务。数据库可靠副作用采用公共一致性方案。

启用 Kafka 事务时，每个运行实例的事务身份满足客户端隔离要求，读取事务结果时明确隔离级别。不要将 Exactly Once 扩展解释为外部 HTTP 或数据库执行恰好一次。

## KAFKA-004：验证和观测

验证发送失败、确认超时、重复、分区顺序、批次部分失败、业务提交后崩溃、再均衡、毒消息、终止主题不可用和重放。

监控 lag、消费耗时、再均衡、发送错误、重试与终止积压；不要把每个 messageId 放入指标标签。测试容器实际配置，不只调用注解方法。

## RABBIT-001：拓扑与依赖

**条件**：实际采用 RabbitMQ。使用兼容的 Spring AMQP/client，infrastructure.config 装配共享连接及 RabbitTemplate；监听容器与入站拓扑定制归 trigger.listener.rabbitmq.config，自有属性归其 config.property。拓扑只能有一个声明所有者，接收方声明的入站队列及绑定不在 infrastructure 重复声明；生产方独有资源由其基础设施配置负责。

通用发送技术实现归 infrastructure.component.rabbitmq，业务发布适配归 adapter.<context>.port，消费在 `trigger.listener.rabbitmq.<context>.XxxConsumer`，消息体映射后调用 case。

必须定义 virtual host、Exchange、Queue、Binding、routing key、队列类型、持久化、复制、TTL、容量、死信与权限。拓扑由应用还是运维声明必须统一，不让两者以不兼容参数争相创建。

连接和 Channel 由框架管理，不在业务代码跨线程共享 Channel。配置连接/请求超时、并发、prefetch 和关闭等待。

## RABBIT-002：生产成功条件

可靠消息联合检查：实际选择的持久消息/队列策略、publisher confirm、不可路由处理以及 broker 可靠性条件。

- confirm ACK 不等于消费者完成业务，也不独自证明消息有有效路由。
- 启用并处理与 routing 契约匹配的 mandatory/returns 行为，返回消息不能记发送成功。
- correlated confirm 按稳定消息身份关联，异步结果和超时纳入恢复状态。
- broker NACK、不可路由、连接中断、确认丢失分别记录真实结果；未知结果不能删除 Outbox。
- TTL、队列满策略可能丢弃或转移消息，必须与可靠性目标一致。

## RABBIT-003：消费、ACK 与重试

容器配置须记录确认模式以及抛出异常后的 requeue/reject 行为。

| 情况 | 执行 |
| --- | --- |
| 业务成功或确认重复成功 | 业务提交后完成本次交付 |
| 暂时失败 | 有界退避，不能无限立即 requeue |
| 永久失败 | 明确 reject/dead-letter 或可靠失败存储 |
| 终止交付失败 | 保留恢复状态，不能正常返回伪装结束 |

手动确认使用当前 Channel 的 deliveryTag。只有该标记及之前所有未确认消息均已完成交付时，才允许使用 multiple 批量确认。

死信不是天然的无损保证；按队列类型和部署配置验证死信转发与目标不可用行为。要求可靠终止记录时使用满足该要求的 broker 配置或持久失败任务。

消费者调用抛异常后由容器错误策略处理；主动 catch 仅在完成已定义恢复时使用，禁止记录日志后直接返回成功。

## RABBIT-004：验证和观测

验证不存在的路由、broker NACK、确认超时、消费者崩溃、未确认消息重投、毒消息、重试耗尽、死信目标不可用以及批量确认范围。

监控 ready/unacked、返回消息、确认延迟、重试和死信年龄。容量与 prefetch 根据处理预算确定并记录于技术基线。

## ROCKET-001：客户端与协议选择

**条件**：实际采用 RocketMQ。确定部署形态、客户端协议、认证、端点与兼容版本。

按部署端点选用 Remoting 或 Proxy 对应的客户端，配置和 ACK API 均取自该客户端版本。

infrastructure.config 装配生产端生命周期和参数；消费订阅及生命周期定制归 trigger.listener.rocketmq.config，自有属性归 trigger.listener.rocketmq.config.property。通用发送技术实现位于 infrastructure.component.rocketmq，业务发布适配归 adapter.<context>.port；消费位于 `trigger.listener.rocketmq.<context>.XxxConsumer`。

## ROCKET-002：Topic、Group 和投递

定义 Topic、Tag、生产和消费 Group、消息 Key、业务 messageId、集群/广播模式、消息大小、保留、超时与权限。

定义消费者组采用集群消费还是广播。广播模式下每个订阅实例均可消费该消息。Tag 仅用于路由筛选。

发送必须检查实际客户端成功状态或异步结果；one-way 发送不能用于要求可靠确认的业务。发送超时保持稳定消息身份并进入恢复。

普通、顺序、延迟/定时、事务消息按已选模式配置，不能将普通消息仅靠某个字段标成延迟消息就认为 broker 会延迟投递。

## ROCKET-003：消费、顺序和重试

按客户端契约返回成功/失败或抛出受识别异常；正常业务路径在业务提交后才返回成功。永久失败已可靠转交终止处理时可按契约结束交付，不表示业务成功；终止转交失败不得静默返回。消费超时及框架再投递会导致重复，必须具备业务幂等。

- 重试次数、退避、不可重试错误与死信处理明确，不能只采用未知框架默认。
- 顺序消息使用稳定业务键/分组，明确一个键的串行范围。
- 严格顺序下阻塞、失败重试和死信跳过的业务后果必须设计；多线程处理不能破坏同键次序。
- 重放从保留的原始事实恢复，不修改 messageId 来强行再次执行已完成副作用。

## ROCKET-004：事务消息

仅在 TX-001 的替代条件满足且项目已明确选择事务消息方案时使用。定义本地事务状态存储、事务执行和回查的映射；它承担同一事实的可靠生产责任，不再默认添加 Outbox 表、扫描 Job 和第二套发送状态机。

回查基于持久业务事实或事务记录，不依赖进程内 Map。结果未知时返回该协议的未知状态并进入可控恢复，不能一律提交或一律回滚。回查次数、业务保留和最终处理窗口匹配。

事务消息不意味着任意多服务数据库都参与同一个本地事务，消费者幂等与恢复仍必需。

## ROCKET-005：验证和观测

验证客户端真实协议连接、发送结果不确定、消费超时、重复、顺序键、重试耗尽、死信、事务回查和重放。

监控发送错误、消费延迟、积压、重试和死信，明确 broker 与客户端的运维责任。升级客户端验证协议和序列化兼容，不只修改依赖版本。

## STREAM-001：接入与数据职责

**条件**：用 Redis Streams 承担消息处理。按 [REDIS-001](redis.md#redis-001redis-接入与缓存)、[REDIS-002](redis.md#redis-002原子操作和故障) 确认 Redis 版本、持久化、复制、淘汰和内存配置能满足消息保留目标。

infrastructure.config 装配 Redis 共享连接、发送及技术恢复能力；Stream 消费容器、订阅和入口恢复注册归 trigger.listener.redis.config，自有属性归 trigger.listener.redis.config.property。通用 Streams 技术实现默认在 infrastructure.component.redis 平铺；确有独立子能力边界时才按 ARCH-008 拆包，不能固定生成 redis.stream。业务发布适配归 adapter.<context>.port，消费位于 `trigger.listener.redis.<context>.XxxConsumer`。

定义 Stream Key、Group、Consumer 身份、起始 offset、批次和阻塞时长。Group 初始化可重复执行但不能吞掉其他错误。多实例 Consumer 身份可区分，便于 Pending 恢复。

## STREAM-002：消费和确认

生产 XADD 返回记录 ID 不代表业务已消费。记录 ID 和业务 messageId 不混用，重发的同一业务事实保持业务身份。

使用消费组和明确的读取 offset；新消息与 Pending 恢复是两条必须同时设计的路径。禁止循环读取“当前最新位置”而跳过窗口中的记录。

| 操作 | 时机 |
| --- | --- |
| XREADGROUP | 获取记录并进入该组待确认状态 |
| 业务写入 | 执行幂等用例，确认持久结果 |
| XACK | 业务提交或可靠终止处理完成后 |
| XPENDING/claim | 定期识别失联或超时的未完成交付 |

不使用业务执行前自动确认的模式。回调内异步提交后立即确认会丢工作，必须等待真实完成或可靠交接。

## STREAM-003：Pending、接管和终止

必须有恢复扫描和负责组件，不能只消费 `>` 新记录。按实际 Redis 版本使用 XAUTOCLAIM 或等效 claim 机制，确定空闲阈值、单批上限和恢复速率。

接管阈值与实际最长处理、心跳和超时相协调，避免正常任务被抢占后并发重复。接管不消除业务幂等需求。

重试次数、毒消息和终止存储明确。将失败消息转入终止 Stream/数据库与确认原交付之间有一致性方案；崩溃窗口至少可重放且不静默丢失。

Consumer 清理和 Group 删除之前检查 Pending 归属，不能直接删组解除积压。历史记录重放必须指定业务目标、范围和速率。

## STREAM-004：容量与连接

裁剪不自动保护所有组的未完成业务；按保留窗口、积压和恢复需求设计 MAXLEN/MINID 等实际策略。不能用缓存淘汰或过短 TTL 清除尚需恢复的消息载荷。

按同时阻塞的读取数分配连接和执行线程，并为普通 Redis 请求保留连接容量。停止容器时解除阻塞并归还连接。

## STREAM-005：验证和观测

验证业务提交后 XACK 前崩溃、失联 Consumer 接管、Pending 恢复、重复、毒消息、转终止失败、裁剪影响、Redis 重启和连接耗尽。

监控每组 Pending、最老未确认年龄、消费速率、接管与耗尽次数。PUB/SUB 的离线即丢语义不能替代这些规则。

## 参考

- [Spring Kafka 消费容器](https://docs.spring.io/spring-kafka/reference/kafka/receiving-messages/message-listener-container.html)
- [Spring Kafka 事务](https://docs.spring.io/spring-kafka/reference/kafka/transactions.html)
- [Spring AMQP 模板与发布确认](https://docs.spring.io/spring-amqp/reference/amqp/template.html)
- [Spring AMQP 监听容器](https://docs.spring.io/spring-amqp/reference/amqp/containerAttributes.html)
- [Apache RocketMQ Spring Integration](https://github.com/apache/rocketmq-spring)
- [Spring Data Redis Streams](https://docs.spring.io/spring-data/redis/reference/redis/redis-streams.html)

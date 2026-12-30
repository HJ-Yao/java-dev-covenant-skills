# 中间件资源字典与名称生成

## 目录

- [中心资源字典](#res-001中心资源字典)
- [组件内名称定义](#res-002组件内名称定义)
- [生成器与配置来源](#res-003生成器与配置来源)
- [评审、发布与退役](#res-004评审发布与退役)

## RES-001：中心资源字典
<!-- rule id=RES-001 phase=design on=resource -->

按实际资源及其所有者登记名称、前缀和生命周期。

复用团队已有中心资源平台或文档。没有既定位置时，业务项目使用 `docs/architecture/resource-dictionary.md`。资源首次引入时建立条目，同一份定义只维护一处，通过资源编号关联代码、配置和评审记录。

按逻辑资源或名称模板登记，不枚举每个运行时 Key。必填字段如下。

| 字段 | 内容 |
| --- | --- |
| 资源编号、类型 | 团队字典内唯一且稳定的编号、实际组件及资源类型 |
| 所属服务与上下文 | 事实与资源所有者、环境及租户隔离范围 |
| 用途 | 使用场景及承担的职责 |
| 名称或模板 | 固定名称、动态参数及其含义、命名空间、必要的版本 |
| 使用者 | 创建、读取、写入、删除的服务或任务 |
| 负责人 | 已确认的维护团队和责任人，不能编造 |
| 生命周期 | 创建、更新、失效、清理及退役方式 |
| 定义来源 | 生成方法、常量、配置键和实际声明位置 |
| 变更记录 | 关联需求、PR 或团队评审记录 |

按资源类型补齐下列字段。未使用的资源不预建条目，不为无对应语义的类型填写虚构 TTL。

| 类型 | 专属字段 |
| --- | --- |
| Redis Key | 前缀、数据结构、序列化、TTL 数值或计算规则及单位、续期条件、过期策略、预计数量、预估单条大小、更新策略、清理方式 |
| RabbitMQ | Exchange 类型、Queue、routing key、binding key 及绑定关系、持久化、消息和队列 TTL、容量、死信、声明责任方 |
| Kafka / RocketMQ | Topic、Group、适用的 Tag、分区或队列、路由与顺序范围、保留策略、重试及终止出口 |
| ES | 索引和别名、文档 ID、mapping 来源、更新删除、新鲜度、重建和切换 |
| MongoDB | 数据库及集合名、文档标识、索引及适用的 TTL 索引、更新删除、归档和清理 |
| ZooKeeper | 路径模板、节点类型、创建者、会话失效行为和清理 |

Redis 的 TTL 记录有效时长或到期时间计算规则，过期策略记录写入、覆盖写、访问或续期是否改变期限，以及过期后回源或拒绝等行为。永久保留必须说明理由和清理责任。预估大小注明单位、估算对象及依据，结构内元素数也有预期上界。集群淘汰策略关联技术基线，不将其当作每个 Key 独立可配置的属性。

## RES-002：组件内名称定义
<!-- rule id=RES-002 phase=design on=resource needs=RES-001 -->

技术资源标识及生成规则归 `infrastructure.component.<technology>`。下表包内直接放类，通过类名区分上下文和用途，不再默认按上下文建立子包。

| 内容 | 固定位置与命名 |
| --- | --- |
| Redis 完整 Key | `infrastructure.component.redis.key.<Context>RedisKeyBuilder` |
| RabbitMQ 固定资源标识 | `infrastructure.component.rabbitmq.constant.<Context>RabbitMqConstants` |
| Kafka 固定资源标识 | `infrastructure.component.kafka.constant.<Context>KafkaConstants` |
| RocketMQ 固定资源标识 | `infrastructure.component.rocketmq.constant.<Context>RocketMqConstants` |
| ES 固定索引或别名 | `infrastructure.component.elasticsearch.constant.<Context>IndexConstants` |
| MongoDB 固定集合标识 | `infrastructure.component.mongodb.constant.<Context>CollectionConstants` |
| ZooKeeper 动态路径 | `infrastructure.component.zookeeper.key.<Context>PathBuilder` |

其余固定技术资源标识归所属组件的 constant 包，例如 Redis Streams 的固定 Group 名称。名称由配置提供时沿用配置来源。

其他资源需要动态生成名称时，在所属组件的 key 包使用 `<Context><Resource>Builder`。Context 使用字典登记的业务归属；非业务资源改用其已登记技术职责名称。只在出现实际动态组成规则时创建。

同一业务归属、同一技术组件收敛到一个同类 Builder 或 Constants，不按资源数量、调用者或读写操作拆类。订单详情、订单锁、订单幂等 Key 分别使用 OrderRedisKeyBuilder 的 orderDetail/orderLock/orderIdempotency 方法，不各建 Builder。不同业务分别命名，不建立覆盖所有业务的大常量类。只有实际需要的 Builder/Constants 才创建，不机械同时生成两者。

名称完全来自外部配置且不需要动态生成时，直接复用既有绑定。Trigger 与 Infrastructure 共同使用的 Topic、Group、Queue、Exchange 等部署资源名必须以统一配置为事实源，各自按所属协议或基础设施职责绑定；不在两边复制常量或让 trigger 引用 infrastructure。消费注解按框架支持的配置占位符订阅，不把凭据或任意业务输入拼进资源表达式。

组件可以包含本项目的上下文资源标识。生成器、常量及通用技术实现不引用领域模型、case、trigger 或本服务 api。需要业务判断、领域对象映射或业务协议翻译的代码归对应 adapter。配置与业务适配共同引用所属组件中的定义。

## RES-003：生成器与配置来源
<!-- rule id=RES-003 phase=code on=resource needs=RES-002 -->

禁止在业务逻辑、发布或消费代码中散落硬编码前缀和资源名称，名称的定义集中在 RES-002 的生成器、常量或既定配置来源。

本专题的名称生成器指 KeyBuilder/PathBuilder，属于从既有标识构造完整资源名称；与 ARCH-007 生成新标识或新值的 Generator 区分，不因术语相近改成 XxxGenerator 或允许名称构造访问存储。

- 动态名称的前缀为 private，提供参数明确的具名方法，返回完整 Key 或路径。调用方不补前缀或继续拼接。
- 每个生成方法和资源常量的 Javadoc 关联字典资源编号。参数说明业务标识、租户和其他隔离维度的含义。
- 生成器只执行标识校验、编码和名称生成。不得访问存储、设置 TTL、发送消息或判断业务资格。
- 名称模板明确动态段的边界和编码规则，外部标识中的分隔符不能造成不同参数生成同一名称。已有实际名称的编码规则变更执行 RES-004。
- 通用 KeyUtil 仅在多个生成器共享同一编码或拼接算法时提取，不向调用方开放任意前缀加任意参数来绕过具名方法。
- 固定资源标识使用用途明确的常量。Exchange、Queue、routing key、binding key 分别命名，绑定关系由配置或运维实际声明。
- 不为生成器创建单一实现的接口、Factory 或 Manager，不为同一资源同时维护 Constants 和重复前缀定义的 Builder。
- Redis Cluster 的 hash tag 只在已确定的多 Key 同槽需求下设计，验证分片分布。不能给全部 Key 加同一个 tag。
- 配置提供实际资源名时，以配置为唯一来源。生成器通过已确认的参数或构造依赖取得配置值，不再定义另一份同义名称。

TTL、容量、超时等实际执行值由配置或既定代码策略维护，字典记录含义、约束及其来源。写入和续期复用同一策略，禁止字典、适配器和生成器各维护一份不同默认值。

单个已有客户端能够完成技术操作时由适配器直接使用，不因建立名称生成器再增加转发客户端。生成器不负责建立 Exchange、Queue、索引或节点。

## RES-004：评审、发布与退役
<!-- rule id=RES-004 phase=deploy on=resource needs=RES-001 -->

**条件**：新增资源，或修改名称模板、隔离维度、数据结构、序列化、TTL、容量、更新清理、绑定、保留或所有权。

1. 在同一次需求或 PR 中提交字典、相关代码与配置、影响范围、兼容及恢复方案。
2. 上线前完成团队既定资源评审。记录已确认负责人和可核对的评审结论，未完成时如实报告待评审，不能由 Agent 编造批准。
3. 存量名称、结构或生命周期变化时，明确旧新应用的读写、旧资源迁移或自然到期、重放窗口、清理与回滚。需要双读或双写时记录期限和退出条件，不默认所有变更都采用双写。
4. 按实际组件验证名称一致性、隔离、碰撞、TTL 及续期、绑定路由、容量和清理。比较配置类、读写删除及补偿使用的定义，不能只测试字符串格式。
5. 上线后核验实际数量、大小、TTL、积压及清理效果，将与预估的偏差更新到字典。部署或监控访问遵循当前授权，未执行时记录待核验。
6. 停止写入并确认没有仍需访问或重放的旧调用者，完成约定清理后标记退役。保留资源编号和变更历史，不立即将旧名称分配给不同语义。

资源评审复用团队已有流程，不要求部署新平台。新增或修改资源时读取本专题，不因普通 Java 改动要求重审所有已有资源。

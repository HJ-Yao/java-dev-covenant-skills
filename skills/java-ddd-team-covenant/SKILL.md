---
name: java-ddd-team-covenant
license: MIT
description: >-
  为采用 Java、Maven、Spring 和 DDD 七模块架构的团队执行需求分析、领域建模、
  技术设计、编码审查及交付验证。用于新需求、业务规则变更、中间件接入和相关重构，
  明确模块依赖、类的新增命名、对象转换、设计模式、分布式一致性、配置和日志。
---

# Java DDD 团队开发规范

## 使用范围

按任务匹配下表各行。链接指向规则标题时，读取该标题至下一个同级标题；涉及多个操作时合并所需章节。仅审核时输出问题和位置。用户明确要求优先；存量工程先查项目决策及受影响的调用链，普通需求不触发全量迁移，授权重构按明确范围执行本规范。规则条件成立时执行；缺少会改变业务结果的条件时向使用者确认。

## 执行流程

1. 分析需求。明确目标、输入来源、拒绝条件和验收场景。
2. 建模。新业务、功能或业务重构先执行事件风暴与四色建模，确定上下文、不变量、状态迁移和协作；不由需求名词直接生成类。
3. 设计。按职责列出新增、修改、复用的类型、包路径、依赖和验证方式。重构还需列出保留、替换、合并与删除的能力。仅增加展示字段时沿原查询链路修改。
4. 编码。业务入口经过 case（Java 包 `usecase`），由领域模型维护业务规则。仓储实现隔离业务输入与 DAO 入参。新增或修改的手写 Java 声明按注释专题写 Javadoc，并执行参数排版、接口命名及实际异常响应检查。
5. 验证。运行能覆盖本次变更的检查，核对真实中间结果、失败后状态和恢复行为；记录当前源码对应的结果和未验证项，不沿用旧的通过结论。
6. 交付。涉及发布时确认兼容顺序、观测与回滚方式。部署和推送遵循当前授权。

## 专题读取

| 触发条件 | 必须读取 |
| --- | --- |
| 新业务、功能开发、业务重构或验收条件变更 | [需求与建模](references/requirements-and-modeling.md) |
| 新建项目，修改模块、包、接口或依赖 | [架构与分包](references/architecture-and-packages.md) |
| 新增/调整 component、技术辅助类或技术模型 | [组件边界](references/architecture-and-packages.md#arch-006组件与资源边界)、[技术命名](references/architecture-and-packages.md#arch-007技术类型命名)、[类与包创建](references/architecture-and-packages.md#arch-008技术类与包的创建) |
| 中间件、存储或观测系统首次接入与替换 | [接入落点](references/architecture-and-packages.md#arch-009中间件与观测落点)，再按下表读取所用操作专题；仅接入 SDK 不自动新增组件 |
| 新增类、字段或修改输入输出、查询和转换 | [类与转换](references/classes-and-conversions.md) |
| 编写业务逻辑、条件分支、枚举或设计模式 | [编码与模式](references/coding-and-patterns.md) |
| 反射/插件能力的注册、参数描述或绑定执行 | [注册契约](references/coding-and-patterns.md#可执行能力注册)；失败处理加读 [DIST-001](references/consistency-and-errors.md#dist-001幂等与结果不确定) |
| 编写或修改 Java 类型、字段、构造器、方法、枚举或注释 | [Java 注释](references/java-comments.md)、[声明与排版](references/coding-and-patterns.md#code-004声明与参数排版)、[命名与接口](references/classes-and-conversions.md#cls-002命名与接口) |
| 写入、事务、幂等、并发、重试、错误码或异常响应变更 | [一致性与异常](references/consistency-and-errors.md) |
| 配置装配、属性绑定、YML、XML、日志、指标或追踪变更 | [配置与日志](references/configuration-and-logging.md) |
| 测试、审查、交付、部署或 Maven 制品发布 | [验证与交付](references/verification-and-delivery.md) |
| 仓储或 DAO 方法、SQL 入参、查询结果 | [DB-002](references/database.md#db-002仓储与-sql)、[DB-004](references/database.md#db-004dao-参数隔离)、[DB-005](references/database.md#db-005返回类型与联表读取) |
| MySQL 建表或改表 | [MYSQL-001](references/database.md#mysql-001字段与基础列)、[MYSQL-002](references/database.md#mysql-002类型与表设计)、[MYSQL-003](references/database.md#mysql-003索引与关联上限)、[MYSQL-004](references/database.md#mysql-004版本与条件写入) |
| MySQL 联表分页 | [DB-004](references/database.md#db-004dao-参数隔离)、[DB-005](references/database.md#db-005返回类型与联表读取)、[MYSQL-003](references/database.md#mysql-003索引与关联上限)、[MYSQL-005](references/database.md#mysql-005sql-与数量边界)、[MYSQL-006](references/database.md#mysql-006xml-与结果映射) |
| 编写 MySQL 查询、插入、更新或删除语句 | [SQL 与数量边界](references/database.md#mysql-005sql-与数量边界)；修改 MyBatis 字段映射时加读 [MYSQL-006](references/database.md#mysql-006xml-与结果映射) |
| MySQL 条件更新或快照冲突 | [MYSQL-004](references/database.md#mysql-004版本与条件写入)、[TX-001](references/consistency-and-errors.md#tx-001事务归属) |
| 数据源、分片或读写路由 | [DB-001](references/database.md#db-001数据库接入与路由)；涉及事务加读 [TX-001](references/consistency-and-errors.md#tx-001事务归属) |
| 结构或数据迁移 | [DB-003](references/database.md#db-003迁移)；MySQL 加读 [MYSQL-007](references/database.md#mysql-007验证与迁移) |
| Redis 连接、缓存、原子操作或故障 | [连接与缓存](references/redis.md#redis-001redis-接入与缓存)；连接配置加读 [CFG-001](references/configuration-and-logging.md#cfg-001配置类与参数)；原子操作和故障读 [REDIS-002](references/redis.md#redis-002原子操作和故障) |
| 新增或修改 Key 前缀、MQ 资源、索引、集合或节点路径及其生命周期 | [中间件资源管理](references/resource-management.md) |
| Elasticsearch 查询、索引或同步 | [Elasticsearch](references/elasticsearch.md) |
| 消息发布、消费或协议变更 | 按[消息目录](references/messaging.md#目录)选择公共规则和所用中间件的同类操作。首次接入读取公共规则及该中间件全部章节 |
| 可靠通知或事务消息 | [MSG-003](references/messaging.md#msg-003生产与可靠投递)、[TX-001](references/consistency-and-errors.md#tx-001事务归属)；RocketMQ 事务消息加读 [ROCKET-004](references/messaging.md#rocket-004事务消息) |
| 消费失败、重试或接管 | [MSG-004](references/messaging.md#msg-004消费和确认)、[MSG-005](references/messaging.md#msg-005重试顺序与恢复)，再按组件选 [Kafka offset](references/messaging.md#kafka-003offset异常和事务)、[RabbitMQ ACK](references/messaging.md#rabbit-003消费ack-与重试)、[RocketMQ 重试](references/messaging.md#rocket-003消费顺序和重试) 或 [Streams 确认](references/messaging.md#stream-002消费和确认)与[接管](references/messaging.md#stream-003pending接管和终止) |
| 首次接入 Redis Streams | 消息公共规则、[STREAM-001 至 STREAM-005](references/messaging.md#stream-001接入与数据职责)，加读 [REDIS-001](references/redis.md#redis-001redis-接入与缓存)、[REDIS-002](references/redis.md#redis-002原子操作和故障) |
| XXL-JOB、ZooKeeper 或调度协调 | [调度与协调](references/scheduling-and-coordination.md) |
| Spring Cloud Alibaba、服务治理、RPC 或第三方服务 | [服务治理与集成](references/cloud-and-integrations.md) |
| Guava、Commons、JSON、MapStruct、Lombok 或本地缓存 | [工具库](references/libraries.md) |

接入中间件时，在项目技术基线中记录兼容版本、配置归属、资源生命周期、超时与容量、成功与失败条件、恢复措施、指标及验证方式。

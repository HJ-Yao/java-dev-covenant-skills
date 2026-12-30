# Elasticsearch 查询与数据同步

## ES-001：职责与接入
<!-- rule id=ES-001 phase=design on=search -->

统一装配客户端与连接。业务索引文档、mapping、查询 DSL 和同步映射由对应存储或外部系统适配器负责。契约使用业务术语，不暴露 ES 客户端类型。

标准客户端已能完成时不新增 Operations/Client 包装，不把业务索引文档收进公共组件，也不因使用搜索默认创建独立领域或读模型中转层。

用例不构造 DSL，领域不带 ES 注解。业务搜索条件可以是领域 Query，文档是技术模型，不复用为聚合。保留 `_id`、`_index` 等原生元字段，不套用 MySQL 字段或单表 PO 的命名规则。

先确认集群与客户端实际兼容版本、连接/请求超时、连接池、认证及生命周期；不复制不匹配客户端 API。

## ES-002：索引与查询
<!-- rule id=ES-002 phase=code on=search needs=ES-001 -->

索引及别名在项目资源字典登记，代码使用统一的名称来源。每个索引记录文档 ID、字段类型、分析器、分片副本依据、租户隔离和允许延迟。需要全文检索与精确过滤的字段分别设计，不能全部动态映射。

- 查询有超时、结果数量和聚合桶上限，用户不能提交任意 DSL。
- 排序使用稳定次序；深分页采用与版本及一致性要求匹配的 search_after/PIT 等既定方案，不无界扩大 from/size。
- 只返回契约需要字段，不为查询加载整套写模型。
- 部分分片失败、bulk 单条失败或超时不能直接报整体成功。
- 多租户范围在查询中由可信上下文限制，不能仅依赖客户端给 tenantId。

## ES-003：查询副本与同步
<!-- rule id=ES-003 phase=code on=replica needs=ES-002 -->

独立存储副本必须说明业务收益、权威事实源和新鲜度要求，不能因为使用 DDD 就强制引入。

| 问题 | 必须规定 |
| --- | --- |
| 初始化 | 全量读取范围、快照/增量衔接与断点 |
| 重复 | 稳定文档 ID 和幂等写入 |
| 乱序 | 业务版本或等效顺序保护，旧消息不覆盖新状态 |
| 删除 | 明确删除传播和重放时的处理 |
| 失败 | 有界重试、失败条目、告警和恢复 |
| 新鲜度 | 可见延迟、积压监控、业务允许范围 |
| 重建 | 新索引构建、校验、增量追平和别名切换 |

mapping 变更不兼容时建立版本化索引，校验新索引、追平增量后切换别名，保留可恢复的索引和增量位置。

ES 近实时读取不代替权威状态检查。余额扣减、取消/支付竞争等最终判断由满足一致性要求的事实源保护。

## ES-004：验证
<!-- rule id=ES-004 phase=test on=search,replica needs=ES-002 check=tests -->

验证分词与精确过滤、稳定分页、租户隔离、重复和乱序、删除、部分失败、重建后追平及别名切换。

## 参考

- [美团智能支付实践](https://tech.meituan.com/2018/04/19/trade-high-availability-in-action.html)：独立查询中心实践，不代表必须使用 Projection 包或后缀。
- [CQRS 模式](https://learn.microsoft.com/en-us/azure/architecture/patterns/cqrs)：读写模型可先共用数据库，不要求事件溯源。
- [Elasticsearch Java 传输层](https://www.elastic.co/docs/reference/elasticsearch/clients/java/transport)：客户端提供网络和序列化能力，不据此生成同义包装。

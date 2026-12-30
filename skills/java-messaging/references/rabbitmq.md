# RabbitMQ

## RABBIT-001：拓扑与依赖
<!-- rule id=RABBIT-001 phase=design on=rabbit+setup,rabbit+topology,rabbit+first,rabbit+consumer,rabbit+recovery,rabbit+retry needs=MSG-001 -->

使用兼容的 Spring AMQP/client。出站装配管理共享连接及 RabbitTemplate，消费端负责监听容器与入站拓扑。每项拓扑只由一方声明，生产端只声明自身负责的资源，不重复声明接收方管理的队列和绑定。

必须定义 virtual host、Exchange、Queue、Binding、routing key、队列类型、持久化、复制、TTL、容量、死信与权限。拓扑由应用还是运维声明必须统一，不让两者以不兼容参数争相创建。

连接和 Channel 由框架管理，不在业务代码跨线程共享 Channel。配置连接/请求超时、并发、prefetch 和关闭等待。

## RABBIT-002：生产成功条件
<!-- rule id=RABBIT-002 phase=code on=rabbit+producer,rabbit+first needs=MSG-001 -->

可靠消息联合检查：实际选择的持久消息/队列策略、publisher confirm、不可路由处理以及 broker 可靠性条件。

- confirm ACK 不等于消费者完成业务，也不独自证明消息有有效路由。
- 启用并处理与 routing 契约匹配的 mandatory/returns 行为，返回消息不能记发送成功。
- correlated confirm 按稳定消息身份关联，异步结果和超时纳入恢复状态。
- broker NACK、不可路由、连接中断、确认丢失分别记录真实结果；未知结果不能删除 Outbox。
- TTL、队列满策略可能丢弃或转移消息，必须与可靠性目标一致。

## RABBIT-003：消费、ACK 与重试
<!-- rule id=RABBIT-003 phase=code on=rabbit+consumer,rabbit+retry,rabbit+recovery,rabbit+first needs=MSG-001 -->

容器配置须记录确认模式以及抛出异常后的 requeue/reject 行为。

| 情况 | 执行 |
| --- | --- |
| 业务成功或确认重复成功 | 业务提交后完成本次交付 |
| 暂时失败 | 有界退避，不能无限立即 requeue |
| 永久失败 | 验证 reject/dead-letter 的可靠性，或写入可恢复的失败存储 |
| 终止交付失败 | 保留恢复状态，不能正常返回伪装结束 |

手动确认使用当前 Channel 的 deliveryTag。只有该标记及之前所有未确认消息均已完成交付时，才允许使用 multiple 批量确认。

死信不是天然的无损保证；按队列类型和部署配置验证死信转发与目标不可用行为。要求可靠终止记录时使用满足该要求的 broker 配置或持久失败任务。

消费者调用抛异常后由容器错误策略处理；主动 catch 仅在完成已定义恢复时使用，禁止记录日志后直接返回成功。

## RABBIT-004：验证和观测
<!-- rule id=RABBIT-004 phase=test on=rabbit needs=MSG-001 check=tests -->

验证不存在的路由、broker NACK、确认超时、消费者崩溃、未确认消息重投、毒消息、重试耗尽、死信目标不可用以及批量确认范围。

监控 ready/unacked、返回消息、确认延迟、重试和死信年龄。容量与 prefetch 根据处理预算确定并记录于技术基线。

## 参考

- [Spring AMQP 模板与发布确认](https://docs.spring.io/spring-amqp/reference/amqp/template.html)
- [Spring AMQP 监听容器](https://docs.spring.io/spring-amqp/reference/amqp/containerAttributes.html)

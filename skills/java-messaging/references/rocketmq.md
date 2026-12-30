# RocketMQ

## ROCKET-001：客户端与协议选择
<!-- rule id=ROCKET-001 phase=design on=rocket+setup,rocket+first,rocket+consumer,rocket+recovery,rocket+retry needs=MSG-001 -->

确定部署形态、客户端协议、认证、端点与兼容版本。

按部署端点选用 Remoting 或 Proxy 对应的客户端，配置和 ACK API 均取自该客户端版本。

分别管理生产客户端的参数与生命周期、消费端的订阅与生命周期。

## ROCKET-002：Topic、Group 和投递
<!-- rule id=ROCKET-002 phase=code on=rocket+topology,rocket+producer,rocket+first,rocket+setup needs=MSG-001 -->

定义 Topic、Tag、生产和消费 Group、消息 Key、业务 messageId、消息大小、保留、超时与权限。

定义消费者组采用集群消费还是广播。广播模式下每个订阅实例均可消费该消息。Tag 仅用于路由筛选。

发送必须检查实际客户端成功状态或异步结果；one-way 发送不能用于要求可靠确认的业务。发送超时保持稳定消息身份并进入恢复。

普通、顺序、延迟/定时、事务消息按已选模式配置，不能将普通消息仅靠某个字段标成延迟消息就认为 broker 会延迟投递。

## ROCKET-003：消费、顺序和重试
<!-- rule id=ROCKET-003 phase=code on=rocket+consumer,rocket+retry,rocket+recovery,rocket+first needs=MSG-001 -->

按客户端契约返回成功/失败或抛出受识别异常；正常业务路径在业务提交后才返回成功。永久失败已可靠转交终止处理时可按契约结束交付，不表示业务成功；终止转交失败不得静默返回。消费超时及框架再投递会导致重复，必须具备业务幂等。

- 重试次数、退避、不可重试错误与死信处理明确，不能只采用未知框架默认。
- 顺序消息使用稳定业务键/分组，明确一个键的串行范围。
- 严格顺序下阻塞、失败重试和死信跳过的业务后果必须设计；多线程处理不能破坏同键次序。
- 重放从保留的原始事实恢复，不修改 messageId 来强行再次执行已完成副作用。

## ROCKET-004：事务消息
<!-- rule id=ROCKET-004 phase=code on=rocket+transaction,rocket+first needs=MSG-001 -->

项目已选 RocketMQ 事务消息时，核对客户端和平台实际能力，明确本地事务执行、状态存储及回查结果的映射。该事实按事务消息协议恢复，不再登记第二份 Outbox 投递任务。

回查基于持久业务事实或事务记录，不依赖进程内 Map。结果未知时返回该协议的未知状态并进入可控恢复，不能一律提交或一律回滚。回查次数、业务保留和最终处理窗口匹配。

事务消息不意味着任意多服务数据库都参与同一个本地事务，消费者幂等与恢复仍必需。

## ROCKET-005：验证和观测
<!-- rule id=ROCKET-005 phase=test on=rocket needs=MSG-001 check=tests -->

验证客户端真实协议连接、发送结果不确定、消费超时、重复、顺序键、重试耗尽、死信、事务回查和重放。

监控发送错误、消费延迟、积压、重试和死信，明确 broker 与客户端的运维责任。升级客户端验证协议和序列化兼容，不只修改依赖版本。

## 参考

- [Apache RocketMQ Spring Integration](https://github.com/apache/rocketmq-spring)

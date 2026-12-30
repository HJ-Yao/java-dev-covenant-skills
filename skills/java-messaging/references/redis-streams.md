# Redis Streams

## STREAM-001：接入与数据职责
<!-- rule id=STREAM-001 phase=design on=streams+setup,streams+first,streams+consumer,streams+retry,streams+recovery needs=MSG-001 -->

确认 Redis 版本、持久化、复制、淘汰和内存配置能满足消息保留目标。

基础设施负责 Redis 共享连接、发送及技术恢复能力。消费端装配 Stream 消费容器，注册订阅与入口恢复动作。

定义 Stream Key、Group、Consumer 身份、起始 offset、批次和阻塞时长。Group 初始化可重复执行但不能吞掉其他错误。多实例 Consumer 身份可区分，便于 Pending 恢复。

## STREAM-002：消费和确认
<!-- rule id=STREAM-002 phase=code on=streams+producer,streams+consumer,streams+first needs=MSG-001 -->

生产 XADD 返回记录 ID 不代表业务已消费。记录 ID 和业务 messageId 不混用，重发的同一业务事实保持业务身份。

使用消费组和明确的读取 offset；新消息与 Pending 恢复是两条必须同时设计的路径。禁止循环读取“当前最新位置”而跳过窗口中的记录。

| 操作 | 时机 |
| --- | --- |
| XREADGROUP | 获取记录并进入该组待确认状态 |
| 业务写入 | 执行幂等用例，确认持久结果 |
| XACK | 业务提交或可靠终止处理完成后 |
| XPENDING/claim | 定期识别失联或超时的未完成交付 |

不使用业务执行前自动确认的模式。向线程池提交工作不代表业务完成。只有在协议明确约定持久交接为本次消费结果，并验证交接后可独立恢复时，才可在交接提交后确认，不能将下游业务记为已成功。

## STREAM-003：Pending、接管和终止
<!-- rule id=STREAM-003 phase=code on=streams+recovery,streams+retry,streams+consumer,streams+first needs=MSG-001 -->

必须有恢复扫描和负责组件，不能只消费 `>` 新记录。按实际 Redis 版本使用 XAUTOCLAIM 或等效 claim 机制，确定空闲阈值、单批上限和恢复速率。

接管阈值与实际最长处理、心跳和超时相协调，避免正常任务被抢占后并发重复。接管不消除业务幂等需求。

重试次数、毒消息和终止存储明确。将失败消息转入终止 Stream/数据库与确认原交付之间有一致性方案；崩溃窗口至少可重放且不静默丢失。

Consumer 清理和 Group 删除之前检查 Pending 归属，不能直接删组解除积压。历史记录重放必须指定业务目标、范围和速率。

## STREAM-004：容量与连接
<!-- rule id=STREAM-004 phase=code on=streams+producer,streams+consumer,streams+capacity,streams+setup,streams+first needs=MSG-001 -->

裁剪不自动保护所有组的未完成业务；按保留窗口、积压和恢复需求设计 MAXLEN/MINID 等实际策略。不能用缓存淘汰或过短 TTL 清除尚需恢复的消息载荷。

按同时阻塞的读取数分配连接和执行线程，并为普通 Redis 请求保留连接容量。停止容器时解除阻塞并归还连接。

## STREAM-005：验证和观测
<!-- rule id=STREAM-005 phase=test on=streams needs=MSG-001 check=tests -->

验证业务提交后 XACK 前崩溃、失联 Consumer 接管、Pending 恢复、重复、毒消息、转终止失败、裁剪影响、Redis 重启和连接耗尽。

监控每组 Pending、最老未确认年龄、消费速率、接管与耗尽次数。PUB/SUB 的离线即丢语义不能替代这些规则。

## 参考

- [Spring Data Redis Streams](https://docs.spring.io/spring-data/redis/reference/redis/redis-streams.html)

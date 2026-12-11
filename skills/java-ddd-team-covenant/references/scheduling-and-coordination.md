# XXL-JOB、ZooKeeper 与协调

## JOB-001：XXL-JOB 接入

**条件**：项目使用 XXL-JOB。trigger.job.config 优先复用自动配置及既有装配，负责执行器、认证、地址、Handler 发现和日志生命周期；自有属性归 trigger.job.config.property。业务入口为 `trigger.job.<context>.XxxJob`，通过 case 执行业务。不因调度入口配置位于 trigger 而改变 JOB-005 的纯技术恢复实现归属。

每个任务明确：Handler 唯一名称、参数格式、执行身份、时区、调度表达式、路由、分片、阻塞、超时、失败重试、批次、断点、结果报告、权限和告警。

依据实际版本使用受支持 Handler/结果 API，不混抄旧 IJob/ReturnT 与新注解形式。任务参数不直接当作 SQL、文件路径或任意执行指令。

## JOB-002：批次和执行结果

| 情况 | 执行 |
| --- | --- |
| 扫描大量业务记录 | 有界批次、稳定游标、明确结束条件 |
| 重复/补发调度 | 复用业务幂等，不假设调度恰好一次 |
| 多实例分片 | 业务范围可分割，迁移分片数后仍可恢复 |
| 并行处理 | 使用受管理有界执行器，等待并汇总真实结果 |
| 部分失败 | 记录成功范围、失败标识及可恢复位置 |
| 中断或超时 | 停止新工作，保存必要状态，保留中断语义 |

禁止提交后台线程后立即向调度器报告成功。锁需覆盖完整工作，不在 execute 提交返回时提前释放。调度器阻塞策略和路由不代替业务约束。

case 复用领域规则，Job 不重写过期、取消资格或额度判断。一个任务扫描、另一个任务恢复时，协调责任和重复行为明确，不能互相无限投递。

## JOB-003：验证和观测

验证重复触发、并发调度、跨实例、分片变化、批次中断、部分失败、超时和执行器停止。监控执行耗时、成功失败数、最老待处理记录和重试耗尽。

调度日志提供定位线索，不代替业务恢复记录。只有日志而没有状态的失败，不能声称可以自动补偿。

## JOB-005：纯技术恢复调度

**条件**：任务仅扫描、抢占、发送、确认、重试或更新投递/租约等技术状态，没有业务资格判断或业务状态迁移。

纯技术 XXL-JOB Handler 归 `infrastructure.component.<technology>.<Purpose>Job`，例如 RabbitMQ Outbox 补发的 `OutboxRetryJob`。先检查已有恢复组件，已有类能够承担 Handler 时在原类注册方法。仅缺少调度接入职责时增加 Handler，不再增加一层只转发的恢复服务或假业务 case/Port。

调用链为 XXL-JOB → 所属 component 的 Handler/恢复能力 → 技术 DAO、既有发送与确认组件 → 条件更新技术状态。Handler 使用当前版本受支持的 XXL-JOB API，向调度器报告完成、部分失败或失败。trigger.job.config 负责执行器及框架 Handler 发现，infrastructure.config 装配本模块恢复能力，app 扫描或导入。框架发现已注册 Handler，不让 trigger 为注册导入 infrastructure 类型；Handler 不反向依赖 trigger 或 case。

Outbox 技术 Mapper、PO、Param 分别归 infrastructure.dao.outbox.mapper、infrastructure.dao.outbox.po、infrastructure.dao.outbox.param；PO 仍按真实或逻辑表名执行 DB-002。恢复组件可以引用这些本模块的技术存储类型，不引用领域模型或业务 DAO 的领域只读结果。扫描和抢占使用有界批次、短事务及持有者/版本条件，MQ 网络发送在数据库事务外完成。重试、确认未知、耗尽及人工恢复执行 MSG-003 至 MSG-005。

任务包含业务规则或业务状态变化时，使用 trigger.job → case 的业务调度路径。一个混合任务分别通过已确定的业务与技术入口执行，不让技术 Handler 直接调用领域对象判断业务资格。

**验证**：覆盖实际 Handler 注册、批次中断、重复触发、并发抢占、陈旧租约、确认丢失、失败状态及结果报告。

## ZK-001：连接与 recipe

采用 ZooKeeper 时，使用与集群版本兼容的 Curator 客户端管理连接、重试及协调操作。

infrastructure.config 配置连接、会话、重试、认证/ACL、路径命名空间及关闭顺序，infrastructure.component.zookeeper 实现技术适配。路径登记及生成执行[资源管理](resource-management.md)。

连接回调的归属和具名 Listener 的创建条件见 MSG-001。Watcher 可能合并或重复通知，依赖最新值作决定时重新读取权威状态。

## ZK-002：所有权与连接状态

| 状态 | 规则 |
| --- | --- |
| CONNECTED | 建立初次连接，不代表自动获得锁或领导资格 |
| SUSPENDED | 暂停依赖当前锁/领导身份的工作 |
| LOST | 原会话相关所有权失效，停止依赖该身份的写入 |
| RECONNECTED | 重新确认资格，不继续假设旧锁有效 |
| READONLY | 不将只读连接当作可写协调资格 |

若失去锁后仍可能有在途写入，且契约要求拒绝旧持有者，在最终资源校验 fencing token 或等效版本。

回调线程不执行长业务；使用有界执行器并跟踪取消和失败。锁等待、释放和客户端关闭属于明确生命周期，释放只针对自己拥有的资格。

infrastructure 的连接回调只维护技术状态与资格，不反向依赖 case。确需触发独立业务用例时，由 trigger 的对应监听适配承接通知并调用 case，按 CFG-001 注册订阅关系；通知丢失的恢复要求另行设计，不能把进程内回调当作可靠队列。

## ZK-003：验证

演练断连、会话过期、重连、领导权转移、重复通知和停止。延迟旧持有者的写入，验证资源端拒绝已失效的资格。

## 参考

- [XXL-JOB](https://www.xuxueli.com/xxl-job/)
- [Curator 连接状态与错误](https://curator.apache.org/docs/errors/)

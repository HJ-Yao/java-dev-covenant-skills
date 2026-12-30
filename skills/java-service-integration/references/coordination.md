# ZooKeeper 与协调

## ZK-001：连接与 recipe
<!-- rule id=ZK-001 phase=design on=coordination -->

采用 ZooKeeper 时，使用与集群版本兼容的 Curator 客户端管理连接、重试及协调操作。

集中配置连接、会话、重试、认证与 ACL、路径命名空间及关闭顺序。按项目资源约定登记路径和生成规则，复用现有技术适配。

优先在已有连接组件注册回调。Watcher 可能合并或重复通知，依赖最新值作决定时重新读取权威状态。

## ZK-002：所有权与连接状态
<!-- rule id=ZK-002 phase=code on=coordination needs=ZK-001 -->

| 状态 | 规则 |
| --- | --- |
| CONNECTED | 建立初次连接，不代表自动获得锁或领导资格 |
| SUSPENDED | 暂停依赖当前锁/领导身份的工作 |
| LOST | 原会话相关所有权失效，停止依赖该身份的写入 |
| RECONNECTED | 重新确认资格，不继续假设旧锁有效 |
| READONLY | 不将只读连接当作可写协调资格 |

若失去锁后仍可能有在途写入，且契约要求拒绝旧持有者，在最终资源校验 fencing token 或等效版本。

回调线程不执行长业务；使用有界执行器并跟踪取消和失败。锁等待、释放和客户端关闭属于明确生命周期，释放只针对自己拥有的资格。

连接回调只维护技术状态与资格。确需触发独立业务用例时，由业务监听入口通过已有回调或事件契约订阅并调用用例。单独设计通知丢失后的恢复措施，不能把进程内回调当作可靠队列。

## ZK-003：验证
<!-- rule id=ZK-003 phase=test on=coordination needs=ZK-002 check=tests -->

演练断连、会话过期、重连、领导权转移、重复通知和停止。延迟旧持有者的写入，验证资源端拒绝已失效的资格。

## 参考

- [Curator 连接状态与错误](https://curator.apache.org/docs/errors/)

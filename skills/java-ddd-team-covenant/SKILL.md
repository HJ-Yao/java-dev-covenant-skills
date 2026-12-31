---
name: java-ddd-team-covenant
license: MIT
description: >-
  为 Java、Maven、Spring 项目做 DDD 需求建模、七模块设计、业务开发、重构和架构审查。
  负责模型、包、类、对象转换、事务和协作边界。业务任务从这里开始，按实际改动选择专项 Skill。
---

# Java DDD 团队开发规范

负责业务边界、七模块、类型及事务设计。专项负责具体实现与验证。指定局部目标时只跟踪其影响。单纯建模或分层审查不展开技术实现。

技术设计前列出范围、差异、拟使用的 Skill 及每批验收目标。全量任务按实际职责审查模型、入口、用例、适配、配置、测试和交付，逐批记录证据，完成所有批次才可报告全量通过。先核实事实和推断，冲突以用户要求和已确认决策为准。无法判断且会改变业务或兼容性时，说明进展、分歧和影响后询问，继续其余工作。业务入口经 case（Java 包 `usecase`）调用领域行为。部署、推送须有相应授权。

## 执行顺序

根入口负责一次规划。读完所有命中的 `SKILL.md`，专项共用根会话，不另起计划。按**对象、操作、影响**选择事实，含新增、修改、删除、复用和存量审查。只阅读背景不触发改造。仅审查时不修改项目。

1. 从项目根用 Python 3.9+ 运行 `python "<入口目录>/scripts/rules.py" plan --facts "逗号分隔的事实"`。只激活已确认事实对应的专项，不确定的事实用 `--list` 核对。先比对用户要求、项目决策、模块、调用链和返回的候选。候选仅作线索，依赖存在不等于使用。后续操作沿用根入口脚本，加 `--session "<SESSION 路径>"`，串行执行。`plan --facts ...` 增量补充确认的事实，`--details` 看来源。
2. 用 `read` 依次取分析、模型、设计、编码、验证、部署中的命中项。按宿主可显示的字符数用 `--limit` 控制每页预算，默认 4800，单条正文不拆。当前页正文完整进入上下文后，下一次 `read --ack 回执` 确认并取下页。`NEXT record` 后用 `read --ack 回执` 确认末页。回执表示已读，不表示通过。截断时不确认，重读本页。只在当前阶段齐全后实施该批。压缩后用 `read --again ID` 恢复。检索、摘要、转存不能替代正文。
3. 源码先查签名和调用方，再读相关方法、契约和上下文。复用未变化的内容与证据，长日志只取汇总和异常。范围变化或交付前执行 `plan --session "<路径>"`，核对真实差异、未跟踪和删除文件、受影响的调用方。补事实和漏读项，快照或计划变化会清空验收状态，保留已确认且内容相同的正文。复用有依据的未受影响证据，重验受影响项，最后集中记录。

## 本地规则

未限定范围的重构用 `full,refactor`，审查全部模块及实际能力，按业务链路分批实施。局部用 `feature`、`defect`、`display`、`refactor`、`design` 或 `implementation`，契约变化加 `contract`。复核身份和读写范围用 `identity,access,read,write` 中实际项。需求或规则变化加 `business`，事件风暴、四色建模用 `model`。有时序、状态、不变量、外部效果时加 `ordered,state,invariant,side-effect` 中实际项。
- 模块职责 `modules`，分包 `packages`，按涉及模块补 `app,api,trigger,usecase,domain,infra,types`。入口 `entry`，映射 `mapping`，查询 `query`。技术机制 `technical`，存量 `legacy`，拆类 `split`，适配 `adapter`，公共组件 `component`，资源定义或变更 `resource`。复用未改资源不重做登记。
- 领域行为 `behavior`，模式 `pattern,strategy,observer,singleton,dynamic`。事务 `transaction`，可靠通知 `delivery`，Outbox 落库与投递 `outbox`，按需补 `producer,sql`。重复、未知结果、锁、重试、补偿、并发分别用 `replay,unknown,lock,retry,compensation,concurrent`。
- 还要声明专项事实。手写源码 `java`，测试 `tests`，对外 HTTP 入口 `http`，外部访问 `external-service`，日志 `logging`。不能只给任务类别。实际使用的技术按下表条件合并专项，普通 HTTP 服务端不等于调用外部服务。

[architecture-and-packages](references/architecture-and-packages.md) · [business-invariants](references/business-invariants.md) · [classes-and-conversions](references/classes-and-conversions.md) · [consistency](references/consistency.md) · [domain-and-patterns](references/domain-and-patterns.md) · [requirements-and-modeling](references/requirements-and-modeling.md) · [resource-management](references/resource-management.md)

## 按需加载其他 Skill

| 目标 Skill | 加载条件 |
| --- | --- |
| `java-coding-conventions` | 手写 Java、测试、异常契约、Spring 装配、YML、XML 或工具库 |
| `java-data-access` | 持久化、数据源、迁移、缓存、检索或文档存储，含 Redis Streams 首次接入或更改连接、持久化、淘汰、容量策略。仅识别仓储契约或检查 XACK 不触发 |
| `java-messaging` | 消息协议、投递、消费、确认、重试、死信、重放。仅识别领域事实不触发 |
| `java-service-integration` | 外部 HTTP、RPC、SDK、注册配置中心、服务治理、分布式事务组件、调度或协调。仅提供本服务 HTTP 接口或使用存储与消息自带客户端不触发 |
| `java-operations` | 日志、脱敏、上下文传播、指标、追踪、监控、部署或发布 |

从可用清单按完整名称定位。非同级安装用 `plan --with "专项目录"` 指定，多项用系统路径分隔符。缺失时列出名称、用途和受阻步骤，提示复制对应完整目录并重新加载。继续独立部分，不自行安装。只审查既有契约的调用不触发对端实现检查。

## 自动检查

使用本 Skill 的 Java 命令，将脚本名及参数换为下表内容，项目根目录用绝对路径。全量重构在改动前建立基线，改后复查。局部任务只处理授权范围，纯设计不执行源码检查。

| 对象 | 脚本及参数 | 复核 |
| --- | --- | --- |
| 七模块结构、装配位置、模块依赖、适配器或组件边界，含全量重构 | `python <Skill目录>/scripts/check_architecture.py <项目根>` | Maven 声明依赖、源码分层与装配位置。继承、动态配置及运行时装配须结合项目构建核实。涉及 Java 和测试时还要执行编码专项检查 |

按 `NEXT` 续查全部结果。退出码 0 仅表示已检项无发现，1 有违规，2 执行失败，3 仅有待核实项。即使有违规也要处理 `REVIEW`，用源代码、项目契约或测试逐项判定。脚本不可用、解析不全或项目结构不适用时改按对应正文核对，列明检查缺口。自动检查不能替代项目构建和行为验收。

## 验收与交付

使用根会话，按相同证据分组执行 `record --ids "ID,ID" --status PASSED --via semantic,检查项 --evidence "位置、命令和结论"`。可用 `"@阶段名"` 表示整阶段，仅限证据确实覆盖全组。按计划的 via 逐项验证，`semantic` 代表人工语义审查。缺证用 `UNVERIFIED`，违规用 `FAILED`，不适用用 `NOT_APPLICABLE` 并给依据。多组共用 `record --batch "<会话目录中的 UTF-8 文件>"`，每行以空格分隔 `ID列表 状态 via列表 证据`，最后一列可含空格。复验覆盖旧结论加 `--replace`。
交付前执行 `report --session "<路径>"`。合并报告一次，列实际范围、已读 Skill 与规则组、五种状态数量、关键证据和缺口。未读、待执行、失败、缺失或未验证均不得声称全部通过。会话记录仅在临时目录。
无 Python 3.9+ 或无法运行脚本时按规则旁的 `on` 和 `needs` 手工取同一正文，在会话内记录结果，明确自动检查未运行。逗号表示任一，`+` 表示同时，`*` 表示该 Skill 必选。正文不可读则暂停对应步骤。

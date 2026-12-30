# 类的新增、命名与对象转换

## 目录

- [新增判定](#cls-001新增判定)
- [命名与接口](#cls-002命名与接口)
- [对象所有权](#obj-001对象所有权)
- [转换判定](#obj-002转换判定)
- [映射与查询模型](#obj-003映射与查询模型)
- [映射归属与验证](#映射归属与验证)
- [查询调用路径与结果](#查询调用路径与结果)

## CLS-001：新增判定
<!-- rule id=CLS-001 phase=design on=full,types,java,classes,contract,mapping -->

逐项检查下列职责，同一需求可命中多项。

1. 已有同一职责：修改或复用，不新增同义类。
2. 新业务目标：新增对应 case，不按技术步骤拆 case。
3. 新业务规则：归入所属模型或领域能力。
4. 新外部依赖：复用或建立必要 Port 和适配实现，不自动增加自定义 Client。
5. 新存储映射：检查 DAO、PO、XML 是否需要新增或修改，不机械生成全套。
6. 新输入输出语义：增加相应载体。
7. 只有经过的层级不同：不增加类型。

展示字段扩展沿现有读取、映射和响应链路修改。

每个新增类写明已有类型不能承担的职责。case 可只做一次领域委托，但不为每次委托增加领域服务。重构时一并检查可合并、可内联和可复用的类型，按已授权范围处理；增加层级或模式名称不是独立职责。

新增技术类型时逐节核对 [ARCH-006](architecture-and-packages.md#arch-006组件与资源边界)、[ARCH-007](architecture-and-packages.md#arch-007技术类型命名)、[ARCH-008](architecture-and-packages.md#arch-008技术类与包的创建)。仅调整组件依赖时只读边界。角色后缀不对应一个子包，也不代表必须创建一个类。

实现清单区分新增、修改、复用、待核实。找不到已有类型先列待核实，创建条件未成立的类不列为新增。输入输出字段以业务契约为准。

## CLS-002：命名与接口
<!-- rule id=CLS-002 phase=design on=full,types,java,classes,contract,mapping needs=CLS-001 -->

表中名称用于已通过 CLS-001 判定的类型。

| 职责 | 命名格式 | 创建条件 |
| --- | --- | --- |
| HTTP 资源入口 | `<Resource>Controller` | 新资源或已有入口不能容纳该职责 |
| 对外 Java 契约 | `I<Capability>Service` | 需要发布 Java 服务契约 |
| 协议输入/输出 | `<Operation>RequestDTO`、`<Operation>ResponseDTO` | 外部结构新增或语义独立 |
| 用例 | `<BusinessAction>Case` | 新业务目标 |
| 复合内部写输入 | `<BusinessAction>Command` | 多个相关业务值表达执行意图 |
| 复合内部读输入 | `<BusinessPurpose>Query` | 多个相关业务查询条件 |
| 聚合/实体/值对象 | `<Concept>Aggregate`、`<Concept>Entity`、`<Concept>VO` | 已完成对应建模 |
| 领域服务接口/实现 | `I<Capability>DomainService`、`<Capability>Service` | 无法归属对象的规则，分别位于 service、service.impl |
| 领域事件 | `<Object><CompletedAction>DomainEvent` | 已发生且需要关注的领域事实 |
| 仓储契约/实现 | `I<Concept>Repository`、`<Concept>Repository` | 实际持久化或查询需求 |
| 外部能力契约/实现 | `I<Capability>Port`、`<Capability>Port` | 需要语义隔离 |
| 自定义客户端 | 具体类 `<Provider>Client`，满足接口条件时为 `I<Provider>Client` | 见下文的提供者协议边界 |
| 数据访问类型 | 由数据访问专项 DB-002、DB-004 命名 | 已明确关系型数据访问或映射缺口 |
| MQ 业务消费 | `<MessagePurpose>Consumer` | 消息业务入口 |
| 非 MQ 业务监听入口 | `<NotificationPurpose>Listener` | 实际通知需要触发 case，归 trigger 对应技术入口 |
| 独立技术监听器 | `<TechnicalEvent>Listener` | 框架要求独立类型/具名 Bean、同一回调至少两处注册，或需独立维护状态/资源/生命周期；不以此限制业务入口 |
| 业务调度入口 | `<BusinessAction>Job` | 调度器触发业务用例 |
| Spring 绑定、装配与自有 starter | 由编码专项 CFG-001 命名 | 存在框架未覆盖的装配或应用自有参数 |
| 技术组件实现及辅助结构 | ARCH-007 的固定职责后缀与技术模型名称 | 先满足 ARCH-008，不生成 Registry/Executor/Builder 全套 |

命名来自统一语言，优先准确表达业务动作。不要为缩短类名省略操作对象、条件或结果。变量、普通接口前缀及覆写方法按编码专项执行。

MQ 消费类即使实现框架 Listener 接口也使用 Consumer，不再包一层 Listener。连接或会话回调默认在已有组件注册，只有满足表中独立技术监听器的条件时才建类。要触发业务用例的通知直接交给 trigger 入口。

新增渠道先复用已有领域 Port。只有业务能力或语义实际变化时才改变领域契约，不按提供者复制 case。适配器直接使用受管 SDK 或框架客户端，单个提供者专属的 Client 放在所属 `adapter.<context>.port`。只有 SDK 未覆盖的签名原文、协议会话、统一错误翻译或多个适配器共用的调用流程需要独立维护，才提取自定义 Client。只有至少两种实际可替换实现、明确的模块公开契约，或框架强制声明时才抽接口。共享技术机制的拆类依据见 ARCH-008，不对已有 SDK/Feign 接口再做纯转发。

case 默认具体类；只有存在至少两种实际可替换实现，或已明确的模块公开边界要求调用方按契约编译并隐藏实现时，才抽取 `IXxxCase`。说明实际调用方和隔离目标；仅为 Mock、统一外观或未来可能扩展不能成立。领域服务先满足 DDD-002 的创建条件，再建立 `IXxxDomainService` 与 `service.impl.XxxService`，不为每个 case 或聚合配一套领域服务。

存量项目已有 `I<Xxx>Case + <Xxx>CaseImpl` 决策时，普通需求不整批删除接口；明确授权的重构范围执行 ARCH-001。

## OBJ-001：对象所有权
<!-- rule id=OBJ-001 phase=design on=full,contract,mapping,entry,adapter needs=CLS-002 -->

| 对象 | 归属 |
| --- | --- |
| 对外请求响应 | api |
| 单领域能力的 Command/Query | `domain.<context>.model.command/query` |
| 跨领域组合且无单领域拥有完整语义的复合输入/结果 | `usecase.<workflow>.<capability>.model.command/query/result`；workflow 不是领域上下文 |
| 领域行为结果或只读业务结果 | domain，按其含义建模 |
| 数据库、ES、出站调用的第三方 SDK 类型 | infrastructure |
| 入站协议必需的 Servlet、RPC、broker 封装和确认句柄 | trigger 对应入口内部；不进入 case/domain 的字段、签名或模型 |
| 数据库 SelectParam/UpdateParam/DeleteParam | 按 ARCH-003 的 dao 结构放入 `param`，与 `po` 并列 |
| 第三方入站消息 | 按 ARCH-003 归所属消费入口 |
| 需要独立表示的本服务对外消息传输结构 | infrastructure 的消息发布适配内部 |
| 组件技术 Definition/Schema/Result/Enum、注解和框架扩展 | 所属 component 能力包默认平铺，按 ARCH-007 决定独立类型与可见性，不搬入 domain 或 types |

不可为了复用将 case 类型移入 types。模型所有权决定依赖方向，不由调用链上谁先创建它决定。

HTTP 业务方法按以下条件确定签名和结果：

- 外部业务字段按顶层字段数计，0–2 个可直接入参，超过 2 个封装为 `<Operation>RequestDTO`。禁止用 Map 接收业务参数。只统计外部业务字段，认证上下文、Servlet 请求/响应和其他必要框架参数不计入 0–2 个业务字段门槛。DTO 内字段采用已确认的接口契约，原本具有独立语义的嵌套对象保留其结构。框架参数按实际入口需要声明，禁止将其放入 DTO、Command/Query 或传给 case/domain。
- trigger 提取可信身份值后交给 case，Servlet、安全框架对象留在入口。外部 DTO 即使与内部模型字段相同也要映射。内部契约只需一个标识或已有值对象时直接传值，多个值共同表达业务意图时才使用 Command/Query。
- 普通响应使用统一包装。无数据用已有成功响应，单个标量或标量集合直接包装。多个业务字段（含多字段集合元素）使用对应 ResponseDTO。文件和流式传输使用框架对应响应类型。

## OBJ-002：转换判定
<!-- rule id=OBJ-002 phase=design on=full,contract,mapping,entry,adapter needs=OBJ-001 -->

| 边界/条件 | 执行 |
| --- | --- |
| 外部 DTO 进入内部模型 | 隔离契约，转换为内部输入，即使暂时字段相同 |
| 内部语义相同、模块依赖合法，且不跨业务输入与 DAO 入参边界 | 复用现有对象 |
| 跨领域复合输入拆给单领域 | 提取所需标识/值；有新复合语义才建对象 |
| Command/Query 进入 DAO | 仓储实现转换为标量、PO 或数据库 Param；即使字段相同也不直接传业务输入 |
| Query 计算 SQL offset 等 | 仓储实现计算并映射到 DAO 参数，不另建中转的仓储 Query |
| PO 加载领域对象 | infrastructure 映射，识别损坏数据，不能套业务新建流程重置状态 |
| 领域实体/聚合写入 | infrastructure 映射到 PO 或数据库参数，DAO 不接收聚合 |
| SQL 返回领域只读结果 | 允许 DAO 直接映射无持久化注解的领域 VO，仓储不再复制同结构结果 |
| 内部结果输出协议 | trigger 映射，只暴露契约字段 |
| 第三方请求响应 | infrastructure 映射，校验外部语义 |
| 领域事件对外发布 | 发布适配映射为消息契约 |

DAO 的标量、集合、PO 与 Param 选择执行数据访问专项 DB-004。

## OBJ-003：映射与查询模型

### 映射归属与验证
<!-- rule id=OBJ-003.common phase=design on=full,mapping,query needs=OBJ-002 -->

| 映射 | 所有者 |
| --- | --- |
| 外部协议与内部输入/输出 | trigger 对应入口 |
| usecase 自有复合输入与各领域输入、跨领域合成结果 | usecase 所属能力；满足提取条件时用其 assembler 包 |
| 持久化、ES、第三方协议与领域类型 | infrastructure 对应适配 |

usecase 映射器可以引用 case 自有类型与领域类型，不能放入 infrastructure 或 domain 制造反向依赖。业务计算仍归领域，Assembler 不靠移动代码接管规则。

- 已采用 MapStruct 的项目在满足所属边界的提取条件时使用现有映射体系，并检查未映射字段；不为每个 DTO 单独生成一个映射器。
- Assembler 不执行计价、权限或状态迁移，不查询数据库以隐藏副作用。
- 禁止 JSON 往返和反射批量复制替代语义映射。

**验证**：每个新增类型都有独立语义；没有反向依赖；序列化字段、空值和枚举兼容可检查；新增字段不会因映射遗漏而静默消失。

### HTTP 映射
<!-- rule id=OBJ-003.http phase=design on=full,http,entry needs=OBJ-003.common -->

- 对每个 HTTP 输入或输出单独判定，不计统一响应包装。标量可直接传递。只构造一个目标对象，各值均可直接赋值（getter、构造器、builder 或 setter），且无分支、循环、元素映射、解析、格式或单位转换、默认值处理时，复用已有同资源 HttpAssembler；不存在则直接在 Controller 构造。字段数不影响判定。
- HTTP 映射不满足上述直接赋值条件时，在 `trigger.http.assembler.<context>` 创建或扩展具体类 `<Resource>HttpAssembler`；采用接口映射器时为 `I<Resource>HttpAssembler`，Resource 与 Controller 资源名一致。Servlet 对象和认证框架对象由 Controller 解析，Assembler 只接收协议字段和已提取的值。

### 用例映射
<!-- rule id=OBJ-003.case phase=design on=full,usecase needs=OBJ-003.common -->

- 用例内部组合映射默认留在当前 case，私有方法执行 CODE-001；同一能力内至少两个 case 复用相同的含分支、循环、元素映射、解析、格式或单位转换、默认值处理的映射规则时，才提取/扩展所属能力的 assembler，命名 `<Capability>CaseAssembler` 或接口 `I<Capability>CaseAssembler`。不能仅因跨域、构造多个对象或存在一段转换就增加类。领域调用与业务决策仍由 case/domain 承担，不移入映射器。不同协议或层级的映射职责不得因类名相同共享 Bean；检查实际组件名称与 MapStruct 生成实现的注册冲突。

### 基础设施映射
<!-- rule id=OBJ-003.infra phase=design on=full,infra,adapter needs=OBJ-003.common -->

- 单个仓储使用的持久化映射留在仓储实现；是否抽取私有方法执行 CODE-001，不因转换步骤增加类型。多个仓储只有直接字段赋值时不强制提取。同一领域内至少两个仓储重复使用同一套分支、集合元素映射、解析、单位或存储编码转换、存储空值表达规则时，提取或扩展 `infrastructure.adapter.<context>.assembler.<Concept>Assembler`，不增加 converter/mapper/util 平行包。
- 单个外部适配的协议映射留在 port 实现；同一领域内至少两个 port 适配重复使用同一套上述非直接赋值转换规则时，也提取到 `adapter.<context>.assembler`，供应商专属协议在名称中体现供应商。不同模型分别命名，不把整个领域全部协议塞进一个 Assembler；不按每个 PO、Repository、Port 自动创建 Assembler。
- 提取的基础设施 Assembler 默认具体类，不创建单实现接口；已采用 MapStruct 时复用其映射体系，接口仍使用 I 前缀。HTTP、usecase 与基础设施分别执行本节对应门槛，不能把 HTTP 的单次非直接赋值规则套到每个仓储上。

### 查询调用路径与结果
<!-- rule id=OBJ-003.query phase=design on=full,query,display needs=OBJ-003.common -->

- 普通只读查询不为分层形式而加载完整聚合；有独立结构时建立只读结果，不作为可修改聚合。
- 不强制 Projection 后缀或投影层。独立持久化副本必须有新鲜度、一致性、删除、重建与监控方案。

| 查询情况| 默认调用路径及返回 |
| --- | --- |
| 单领域、无额外业务规则 | trigger → case → 领域 Repository → 仓储实现 → DAO。仓储按 DB-005 返回结果，trigger 映射响应 |
| 需要独立领域判断 | case → 所属模型行为或已满足 DDD-002 的领域服务 → 所需 Repository/Port；新服务必须写明具体规则及模型不能承担的原因 |
| 同上下文关联查询 | 仓储实现执行关联 SQL；DAO 可用 XML 直接映射无框架注解的领域只读结果，不为每个联表结果生成 PO 副本 |
| 跨上下文展示 | case 调用各上下文公开查询能力并批量组合为 usecase result，再由 trigger 转响应；不跨上下文直接调用 DAO |
| 已有正式共享查询副本 | 经所属查询能力读取副本；维护事实所有者与新鲜度，不在普通查询需求临时跨库 join |

领域只读结果命名为 `<BusinessPurpose>VO`，位于领域 model.valobj，表示不可变查询快照，不承担聚合修改行为。JavaDoc 明确其快照职责，不能仅凭 VO 后缀认定它具有 DDD 值对象的全部语义。跨域合成的 `XxxResult` 位于 usecase model.result。没有新领域规则就不新增 QueryService/ReadService；没有独立查询边界就扩展现有 Repository，不每种查询建一个接口。返回对象需要格式化展示时在 trigger 处理，不把协议文案放进领域快照。DAO 返回类型及联表边界由数据访问专项 DB-005 统一规定。

分页的内部承载复用项目已有无框架泛型类型；不存在时只建立一份 `types.model.PageResult<T>`，表达 items、long total、pageNumber、pageSize，计数/页码含义由技术基线明确。领域仓储和 case 可以使用它，不能借用 `api.response` 容器制造反向依赖。trigger 将其元素映射为对外 DTO 并复用已有 API 分页协议；不为每个查询再建一份 PageResult。确实采用不计总数/游标协议时沿用该基线的泛型内部结果，不假造 total，也不同时默认创建多种分页体系。

# 模块、分包与依赖

## 目录

- [七模块职责](#arch-001七模块职责)
- [依赖与契约](#arch-002依赖与契约)
- [包职责](#arch-003包职责)
- [入口和装配](#arch-004入口和装配)
- [技术基线](#arch-005技术基线)
- [组件与资源边界](#arch-006组件与资源边界)
- [技术类型命名](#arch-007技术类型命名)
- [技术类与包的创建](#arch-008技术类与包的创建)
- [中间件与观测落点](#arch-009中间件与观测落点)
- [存量技术类型归属](#arch-010存量技术类型归属)

本篇规定七模块的依赖和包位置。接入技术时先确定归属，只有新增技术类型时才判断拆类。下文出现的专项编号由入口按任务选择，单纯讨论分层无需查阅对应产品的实现规则。

## ARCH-001：七模块职责
<!-- rule id=ARCH-001 phase=design on=full,modules check=architecture -->

新项目固定下列模块。按入口确定的范围处理存量工程。普通需求只调整涉及的代码，重构时不得仅因沿用旧结构保留范围内的冲突写法。迁移是否在授权范围内仍有歧义且影响当前实现时，说明影响并确认，继续无依赖工作。已明确允许破坏性改造时，不生成旧名称别名或双轨实现。

| Maven 模块 | Java 根包 | 职责 |
| --- | --- | --- |
| `xxx-app` | `<base>.app` | 启动、运行配置文件、资源加载 |
| `xxx-api` | `<base>.api` | 对外服务接口及其请求响应契约 |
| `xxx-trigger` | `<base>.trigger` | HTTP/RPC/MQ/Job 入站适配 |
| `xxx-case` | `<base>.usecase` | 用例编排 |
| `xxx-domain` | `<base>.domain` | 模型、规则、内部能力契约 |
| `xxx-infrastructure` | `<base>.infrastructure` | 持久化、中间件和外部系统适配 |
| `xxx-types` | `<base>.types` | 不依赖具体业务和框架的公共基础类型 |

`<base>.usecase` 对应 Maven 的 `xxx-case` 模块。Java 包段使用 `usecase`，因为 `case` 是关键字。

`<base>`、`<context>`、`<capability>`、`<workflow>` 是命名占位符，分别替换为项目根包、已建模的领域上下文、用例能力名和跨领域业务流程名，不创建字面同名目录。usecase 的 workflow 分组不等于新增领域上下文，不能据此生成聚合、仓储或业务表。

## ARCH-002：依赖与契约
<!-- rule id=ARCH-002 phase=design on=full,modules,packages,entry,assembly,component needs=ARCH-001 check=architecture -->

| 模块 | 允许的本项目依赖 |
| --- | --- |
| types | 无 |
| api | types |
| domain | types |
| case | domain、types |
| infrastructure | domain、types |
| trigger | api、case、domain、types |
| app | 按实际装配使用其他模块 |

只声明直接使用的依赖。父 POM 的 dependencyManagement 管版本，不代表自动引入依赖。禁止循环依赖和依赖偶然传递的类型。

- trigger 构造领域输入、读取领域结果时可引用 domain 类型，但业务行为调用只经过 case。
- case 不使用外部 API DTO、DAO、SDK 和 infrastructure 实现。
- domain 不依赖 Spring、Servlet、MyBatis、Redis、MQ、外部服务 DTO。无框架纯计算库按工具库专题处理。
- infrastructure 只在外部服务适配器内引用对方发布的 api/client，禁止依赖本服务 api。
- infrastructure 不引用 trigger 或 case 的类型。trigger 不引用 infrastructure。入口配置在所属 trigger 协议中注册本模块组件，基础设施配置只装配允许依赖的类型，执行 CFG-001。
- 不同领域上下文不直接穿透内部模型和服务。跨上下文编排在 case。领域需要隔离的能力经 Port 适配。
- 公共类型不作为搬运业务模型、绕过依赖方向的共享区。

### 外部 Java 服务制品
<!-- rule id=ARCH-002.artifact phase=design on=artifact needs=ARCH-002 -->

调用其他服务时，infrastructure 可以依赖对方发布的 api/client。外部 DTO 在对应 `adapter.<context>.port` 适配器内映射为本领域类型，不进入 domain 或 case 签名。

## ARCH-003：包职责

### 通用分包原则
<!-- rule id=ARCH-003.common phase=design on=full,packages,modules,assembly,entry needs=ARCH-002 check=architecture -->

api、domain、case 按业务在前、职责在后组织。trigger、infrastructure 按技术职责在前、业务在后组织，业务入口、adapter 和 dao 必须按上下文细分。types 按公共用途组织。全局配置和技术组件不强行归入业务上下文。仅为实际需要的类建立包，不预建空目录。

核对包声明、源码路径、模块依赖及实际调用方。涉及跨模块调用时同时检查两端。业务规则、Redis Key、SQL 和 SDK 处理不能因“公共”而放入 app 或 types。

### App 模块
<!-- rule id=ARCH-003.app phase=design on=full,app needs=ARCH-003.common check=architecture -->

`app.Application` 为启动主类。保留运行配置文件，扫描及属性登记按 ARCH-004 执行。

### API 模块
<!-- rule id=ARCH-003.api phase=design on=full,api needs=ARCH-003.common check=architecture -->

| 位置 | 内容 |
| --- | --- |
| `api.<context>`、`api.<context>.dto` | 对外接口及 DTO |
| `api.response` | 对外响应和分页协议 |

### Trigger 模块
<!-- rule id=ARCH-003.trigger phase=design on=full,trigger,entry,http,rpc,consumer,job needs=ARCH-003.common check=architecture -->

| 位置 | 内容 |
| --- | --- |
| `trigger.http.controller.<context>` | HTTP 入口 |
| `trigger.http.assembler.<context>` | 按 OBJ-003 判定的 HTTP 输入输出映射 |
| `trigger.http.filter`、`trigger.http.interceptor`、`trigger.http.exception` | Servlet 过滤、MVC 拦截、MVC 全局异常响应（`GlobalExceptionHandler`） |
| `trigger.rpc.<context>` | 独立 RPC Provider |
| `trigger.listener.<broker>.<context>` | MQ 业务 Consumer。第三方消息结构见下文 |
| `trigger.listener.<technology>.<context>` | 技术通知确需触发用例时放置入口，类型判定见 CLS-002 |
| `trigger.job.<context>` | 调度入口 |
| `trigger.http.config`、`trigger.http.config.property` | MVC、Spring Security、Sa-Token 等 HTTP 入站装配 `XxxConfig` 与自有 `XxxProperties` |
| `trigger.rpc.config`、`trigger.rpc.config.property` | RPC 提供方装配 `XxxConfig` 与自有 `XxxProperties` |
| `trigger.job.config`、`trigger.job.config.property` | 调度入口装配 `XxxConfig` 与自有 `XxxProperties` |
| `trigger.listener.<broker>.config`、`trigger.listener.<broker>.config.property` | 消费入口装配 `XxxConfig` 与自有 `XxxProperties` |

`<broker>` 在消费入口和配置中使用同一包名。Kafka 用 `kafka`，RabbitMQ 用 `rabbitmq`，RocketMQ 用 `rocketmq`，Redis Streams 用 `redis`。仅在第三方入站消息需要独立反序列化结构时创建 `trigger.listener.<broker>.<context>.message`。每个 config 包仅保留 `property` 属性子包，不再按技术或业务细分。

技术回调需要执行业务时，通过框架回调或事件契约连接到 trigger 入口，调用 case。调度任务按是否判断业务资格或修改业务状态区分业务入口与基础设施技术恢复，混合时分开处理。

### Case 模块
<!-- rule id=ARCH-003.case phase=design on=full,usecase needs=ARCH-003.common check=architecture -->

| 位置 | 内容 |
| --- | --- |
| `usecase.<context>.<capability>`、`usecase.<workflow>.<capability>` | 单领域用例用 context 分组，跨领域流程用例用 workflow 分组。复合输入的所有权执行 OBJ-001 |
| `usecase.<context>.<capability>.assembler`、`usecase.<workflow>.<capability>.assembler` | 满足映射提取条件的用例内部组合映射 |

### Domain 模块
<!-- rule id=ARCH-003.domain phase=design on=full,domain,model needs=ARCH-003.common check=architecture -->

| 位置 | 内容 |
| --- | --- |
| `domain.<context>.model.aggregate/entity/valobj` | 聚合根、实体和值对象 |
| `domain.<context>.model.command/query` | 该领域拥有的复合内部输入 |
| `domain.<context>.service`、`domain.<context>.service.impl` | `IXxxDomainService` 接口、`XxxService` 实现。策略、链、树执行 PAT-001 |
| `domain.<context>.adapter.repository/port` | 内部需求方声明的契约 |
| `domain.<context>.event/enums/constant` | 不可变领域事实、业务枚举和局部常量 |
| `domain.<context>.exception`、`domain.<context>.exception.enums` | `XxxBizException` 与领域 `XxxErrorCodeEnum`，执行 ERR-001 |

### Infrastructure 模块
<!-- rule id=ARCH-003.infra phase=design on=full,infra,component,adapter needs=ARCH-003.common check=architecture -->

| 位置 | 内容 |
| --- | --- |
| `infrastructure.adapter.<context>.assembler` | 满足 OBJ-003 提取条件的 `<Concept>Assembler` |
| `infrastructure.adapter.<context>.repository` | 仓储实现 |
| `infrastructure.adapter.<context>.port` | 外部能力适配实现 |
| `infrastructure.dao.<context>.mapper` | MyBatis `I<Concept>Mapper` 接口，不叠加 Dao 转发接口 |
| `infrastructure.dao.<context>.po` | 单表持久化模型 |
| `infrastructure.dao.<context>.param` | 数据库 SelectParam、UpdateParam、DeleteParam。不再按操作拆子包 |
| `infrastructure.config` | 基础设施、出站客户端及领域服务装配的 `XxxConfig`，不按技术拆子包 |
| `infrastructure.config.property` | 基础设施自有 `XxxProperties`，不继续按组件拆子包 |
| `infrastructure.component.<technology>` | 边界看 ARCH-006，自建类型和子包看 ARCH-007、ARCH-008，接入位置看 ARCH-009 |
| `infrastructure.component.<technology>.key` | 具名 Key/路径生成器，按 RES-002 创建 |
| `infrastructure.component.<technology>.constant` | 固定技术资源标识，按 RES-002 创建 |
| `infrastructure.component.<technology>.<Purpose>Job` | 纯技术恢复的独立 Handler，成立条件见下文 |
| `infrastructure.component.errorcode.ErrorCodeRegistry` | 应用级错误码发现、校验与目录，按 ERR-001 判断是否补齐 |

领域契约的实现直接归 `repository` 或 `port`。专属的协议模型、厂商调用和错误翻译跟随所属适配器。`port`、`repository` 下不再按技术、厂商或类型分包。独立的技术机制按 ARCH-006 至 ARCH-008 判定，存量迁移执行 ARCH-010。组件内的业务资源通过 RES-002 的类名前缀区分，不再建立业务子包。

共享连接、认证状态存储、自有 starter 自动装配、领域服务及消息生产端的装配归 `infrastructure.config`。

同一上下文内不同逻辑数据源需要独立映射且同包重名时，仅冲突双方在上下文后加稳定逻辑数据源包段，使用 `infrastructure.dao.<context>.<datasource>.mapper/po/param`。同一模型的物理分片或读写副本不拆。Mapper 资源路径由 DB-002 管理，DAO 入参与返回分别按 DB-004、DB-005 判定。

仅扫描、抢占、发送、确认、重试或更新投递与租约等技术状态的任务由所属 component 承担。已有组件可以注册 Handler 时复用，缺少独立调度入口才创建 `<Purpose>Job`。判断业务资格或修改业务状态的一律进入 `trigger.job.<context>` → case。混合任务分开这两条路径，XXL-JOB 注册与恢复执行 JOB-005。

仅维护连接、会话或客户端状态的回调留在所属技术组件。技术通知执行业务时由 trigger 接入，组件不能反向依赖 case。业务消息发布适配在 `infrastructure.adapter.<context>.port`。采用仓储登记 Outbox 的事实执行 TX-001，不增加第二个发送入口。

### Types 模块
<!-- rule id=ARCH-003.types phase=design on=full,types needs=ARCH-003.common check=architecture -->

| 位置 | 内容 |
| --- | --- |
| `types.exception` | `IErrorCode`、`BaseException`、`BizException`、`SystemException` |
| `types.enums` | `GlobalErrorCodeEnum`、`FailureCategoryEnum` |
| `types.util` | 与具体业务及框架无关的公共纯工具 |
| `types.model` | 实际需要且与领域无关的泛型内部结果，如统一 PageResult |

仅收录可跨业务使用的公共类型，领域专属模型与错误码由所属领域维护。

## ARCH-004：入口和装配
<!-- rule id=ARCH-004 phase=design on=full,entry,assembly,http needs=ARCH-003.common -->

HTTP、RPC、MQ、Job 可调用同一个 case。

case 可直接加载聚合、执行行为并保存，也可直接调用 domain 声明的 Port。领域服务的创建按 DDD-002 判定。没有具体独立规则的转发流程保留在 case。

HTTP 与 RPC 复用同一 Java 契约且参数、结果、失败语义一致时，Controller 可实现 `I<Xxx>Service`。协议行为不同则在各自入口适配同一 case，不能强行合并协议处理。

只服务 HTTP 的操作不为形式强制增加对外 Java 服务接口。需要正式发布或复用 Java 契约时才增加。契约定义与 Spring MVC 注解位置按项目确定的框架版本核对。

入口装配与属性绑定归 trigger 对应协议的 `config` 与 `config.property`。基础设施及出站适配装配归 `infrastructure.config` 与 `infrastructure.config.property`。app 主类保留启动、扫描及 CFG-001 允许的属性登记，不声明业务 `@Bean` 或另建 Config。domain 保持纯 Java，领域服务按其接口在 infrastructure.config 装配。case、Controller 和其他入口通过容器组件注册并构造器注入。starter 已提供所需 Bean 时复用自动配置。验证实际启动、Mapper 和 Properties 加载，不为注册组件增加反向依赖。

## ARCH-005：技术基线
<!-- rule id=ARCH-005 phase=design on=full,modules,baseline needs=ARCH-002 -->

实现前记录实际 JDK、Maven、Spring Boot/Cloud/Alibaba、客户端、数据库驱动和插件版本，核对兼容关系。存量项目不顺带升级。新项目先确定可运行组合。

对尚未确定的技术选择，依次核对以下依据。

1. 用户明确要求优先于本 skill 和已有项目决策。存量差异与迁移按 ARCH-001 的普通需求或授权重构范围处理，不默认迁移，也不拒绝已授权迁移。
2. 没有基线文档但可从构建、配置和运行代码确定的，记录实际事实，不能把缺文档当作缺技术选择。
3. 新项目必须确定 JDK/Boot、构建、事实数据库、迁移方式、JSON 与接口协议。Cloud、MQ、缓存等仅在需求涉及时选择。先给兼容且最小的技术方案，已有授权可完成常规可逆选择。没有授权的重大部署/资源变化不执行。
4. 缺少业务语义、可靠性目标或平台限制而无法选择时，问具体问题，继续无依赖工作，不猜测。版本兼容可由官方资料查明，不把所有技术细节反问用户。

基线优先维护已有设计。新项目的集中记录使用 `docs/architecture/technology-baseline.md`，至少包含已选版本、自动配置和定制边界、查询/分页协议、事务和可靠消息方案、失败分类与超时预算、配置源、验证命令。组件未启用写明未启用，不预建其配置和类。日常变更只更新相关选择，不重走全量选型。

生产确认见 MSG-003，消费确认见 MSG-004，可靠投递方案见 TX-001。团队未规定数值的阈值按业务目标和组件约束写入基线。

新增依赖记录使用模块和用途，版本集中管理。

**验证**　执行 Maven 构建、依赖树、包级依赖检查与实际启动装配测试。API 契约不带运行应用实现依赖。按本次变化检查以下边界，可复用已有 ArchUnit 等工具。

- 排查模块循环和依赖越界，验证 domain 框架隔离、case 不引入 API/技术实现、业务入口不绕 case、不穿透其他上下文、infrastructure 不依赖本服务 api 或 trigger/case、trigger 不依赖 infrastructure。入站必需框架参数允许留在 trigger，但不进入 case/domain。Mapper 不接收业务 Command/Query，仓储契约不暴露 PO/数据库 Param/框架对象。Mapper 返回领域只读 VO 是允许的输出依赖，不能误报或据此开放入参。
- 核对 `adapter.<context>.assembler/port/repository`、`dao.<context>.mapper/po/param`、PO 表名推导、无 Dao→Mapper 转发层、跨领域 workflow 不自动创建 domain、Assembler 创建条件与 Bean 名称冲突。component 按 ARCH-006 至 ARCH-008 验证能力平铺、子包依据、固定职责名称和公开范围，不引用领域模型或入口类型。资源名称 Builder 不访问存储或执行业务规则，不能把此限制扩展到有明确技术协议的新值 Generator。Config 与组件依赖单向，配置按 ARCH-003 归 trigger 对应协议或 infrastructure，属性在各自 config.property。领域服务接口/实现归属、自定义普通接口 I 前缀及注解类型的命名区别同样验证。
- 接入中间件或观测系统时先按 ARCH-009 核对真实客户端、资源与部署位置，验证业务文档/DSL 未进入公共组件、技术 Result 未冒充领域 VO、标准接入未生成空包和转发类。不因技术产品数量增加观测 Java 包。验证真实结果计量、无重复等价采集和有界标签。文档中的访问路径是不同运行职责，不能据图为每条箭头生成一个包装类或把 SDK 同时当作外部资源。

## ARCH-006：组件与资源边界
<!-- rule id=ARCH-006 phase=design on=full,component,adapter,technical needs=ARCH-003.infra check=architecture -->

| 内容 | 归属 |
| --- | --- |
| 业务规则与用例编排 | domain 与 usecase，不放入 component |
| 业务对象映射、查询 DSL、业务文档、外部错误翻译 | `adapter.<context>.repository/port`。映射提取按 OBJ-003 归 assembler |
| SQL Mapper、单表 PO 与数据库 Param | 按 ARCH-003 放在所属 dao 包 |
| 确需自建的技术协议、协调、框架扩展与技术恢复 | `component.<technology>`，按 ARCH-008 判定 |
| 基础设施装配与自有属性绑定 | `infrastructure.config/config.property` |
| 入站协议与业务消费、业务调度 | trigger 对应入口及其 config/config.property |
| 无业务、无框架依赖的公共纯工具 | types 的已有适当位置，不为引入工具库创建组件 |
| 中间件部署、采集、仪表盘 | 部署资源或团队既定平台，不因接入产品就创建 Java 包 |

`<technology>` 表示完整技术能力，可为实际技术名 redis、kafka、rabbitmq、rocketmq、elasticsearch、mongodb、zookeeper，也可为明确用途 tool、errorcode、logging、observation、concurrent、localcache、objectstorage。仅在存在自建类型时建立包。一个能力只有一个确定名称，不并存 es/elasticsearch、mongo/mongodb 等同义目录。相同协议及同一套实现不按厂商复制组件。确有不同协议的实现保留真实技术区别。

能力包内默认平铺，不按 annotation/model/registry/executor/builder/codec、业务上下文、租户或读写操作拆子包，不以 common/base/helper/manager/misc 收容不同职责。类名表达角色。新增包执行 ARCH-008，不按类数或行数拆包。默认仅保留 RES-002 的 key、constant 职责子包，存在对应资源才创建，不预建整套目录。

组件可包含本项目的上下文资源标识，按 RES-002 的类名前缀区分，不引用领域类型。组件默认只依赖 types、第三方技术库和其他组件的必要公开入口。不引用 domain、case、trigger、本服务 api、Config 或 Properties，不形成组件循环。适配器先将领域值转换为技术参数，不能借 Object/泛型把聚合、领域 Command/Query/VO 作为组件输入输出。ERR-001 通过 types.exception.IErrorCode 契约运行时发现领域错误码实现不等于编译依赖领域类型。仅 ARCH-003 中的技术恢复组件可额外使用本模块对应的技术 DAO，不能借此访问业务 DAO 或领域模型。

Config 装配组件、Properties 与 SDK，传入已有标量、必要配置快照或客户端，不为传配置机械创建模型。component 内不建立 config 包。SDK 已覆盖目标操作时适配器直接使用受管客户端，不叠加同参数同结果的转发类。Client 的创建和所属适配包见 CLS-002。不因组件命名表而复制 Client、Repository、Port 或 Assembler。

入口与基础设施共同使用的 MQ 资源名以统一配置为事实源，trigger 不引用 component 的资源类。技术通知连接业务入口执行 CFG-001，不能借组件增加反向依赖。

## ARCH-007：技术类型命名
<!-- rule id=ARCH-007 phase=design on=full,technical,component,adapter needs=ARCH-006 -->

先按 ARCH-008 确认需要独立类型。只为实际存在的职责命名。

默认使用 `<具体技术能力或对象><职责后缀>`，一个类只表达一个确定职责，不同时维护同义 Registry/Manager/Helper。仅在实际存在需区分的实现时使用 `<Variant><Capability><Role>` 增加变体前缀，不为未来替换预建变体层级。已有准确名称不因只有单实现而机械缩短。

| 后缀 | 职责与边界 |
| --- | --- |
| Registry | 注册或发现定义、校验标识、维护查找索引，不承担目标执行与业务编排 |
| Executor | 绑定执行输入、调用目标、处理执行边界。仅有 execute 方法不是创建依据 |
| Builder | 根据已有信息构造结构，不访问存储、发送请求或产生业务事实 |
| Generator | 按明确规则生成新标识或新值。对象映射、结构构造不使用该后缀 |
| Publisher | 确需自建的技术发布流程，不复制 SDK 已提供的同参数发送方法 |
| Operations | 有独立输入输出和失败契约的技术操作，必须写明比直接调用 SDK 增加的批次、租约或一致性语义 |
| Encoder / Decoder | 编码与解码，不执行领域判断 |
| Serializer / Deserializer | 对象与传输表示转换。领域到协议的业务映射仍归适配器 |
| Job | 调度器调用的任务。业务入口与纯技术恢复分别执行 JOB-001、JOB-005 |
| Constants | 固定技术资源标识，不包含动态配置和运维可调阈值 |
| KeyBuilder / PathBuilder | 完整资源名称或路径生成，位置与命名按 RES-002，行为按 RES-003 |

不使用 Component、Service、Manager、Helper 作为无法说明职责时的兜底后缀。第三方已有名称不改。实际框架扩展按对应契约命名，例如 XxxMeterBinder、XxxObservationConvention、XxxTaskDecorator，并验证确实实现该扩展点。技术 Listener 的成立条件和包位置继续执行 CLS-002。不能把业务 Consumer/Listener 搬入 component。

### 技术模型、注解与接口
<!-- rule id=ARCH-007.types phase=design on=full,technical,component,adapter needs=ARCH-007 -->

| 后缀/类型 | 条件 |
| --- | --- |
| Definition | 完整注册或执行定义，如标识、参数规则和目标句柄。自建同义描述不再混用 Descriptor/Metadata/Info |
| Schema | 表达实际格式或结构约束，不泛指普通数据对象 |
| Result | 同时表达多个技术结果维度且现有返回类型无法完整表达。单个值不另包一层 |
| Enum | 组件内封闭的状态或类型集合 |
| 注解 | 按其声明的约束、标记或注册语义命名。注解类型不套普通接口的 I 前缀 |

优先使用 SDK 已有协议类型。组件模型不套领域 VO 后缀，不为每步生成 Input/Context/Result/DTO。业务存储文档与第三方协议 DTO 留在所属适配器。仅一个类使用且框架不要求独立类型的辅助结构作为私有嵌套类型。同包共享、包外不使用的类型采用包级可见。组件外实际调用方或框架确需引用时才公开。不额外建立只转发的门面。

组件内部默认具体类。只有至少两种实际可替换实现、明确的模块公开契约，或框架要求接口声明时才建接口。写明实现或调用方及隔离目标，仅为 Mock、统一外观或未来扩展不成立。本节不取消 domain 的 Repository/Port、已成立的领域服务以及框架 Mapper 的既定契约。

## ARCH-008：技术类与包的创建
<!-- rule id=ARCH-008 phase=design on=full,split,component needs=ARCH-006 -->

先检索现有适配器、组件、SDK、starter 与框架扩展。仅调整依赖和配置即可接入时，清单说明无需增加组件类。每个新类型说明所属类或已有实现不能承担的职责。技术模型、注解和接口执行 ARCH-007，资源名称 Builder/Constants 执行 RES-002、RES-003，异常执行 ERR-001。新增技术行为实现类还须满足下表至少一项，资源定义或数据载体不要求另配执行类。

| 成立条件 | 必须写明的依据 |
| --- | --- |
| 框架要求独立扩展类型 | 扩展契约、实际注册和生命周期 |
| 两个生产调用方复用同一完整技术职责 | 两个实际调用方及共同输入输出，测试调用不计入。只复用一个局部表达式不成立 |
| 独立状态、资源或生命周期 | 由该类实际管理的初始化、共享、并发、关闭或恢复责任。只保存注入的客户端引用不成立 |
| 至少两种实际可替换实现 | 实际实现及选择条件。接口另按 ARCH-007 判定 |
| 独立协议解析、编解码、签名或参数绑定 | 可按协议独立验证的输入、输出、失败语义和支持范围。一次字段映射按 OBJ-003 处理 |

不满足时作为所属类的方法。私有方法执行 CODE-001。命中后仍检查是否只是同参数同结果转发，纯转发不提取。行数、方便 Mock、未来扩展、方法名称含某个模式词、流程步骤数都不能单独触发拆类。

注册时的 Schema 构建可留在 Registry 内。执行器消费同一份已验证 Definition，不重新推导另一套参数规则。单个构建调用不自动生成 Builder。已有定义能承载的共同信息不复制成执行 DTO。拆类不能改变 DIST-001 的调用前后失败及副作用判断。

除 key/constant 外，component 下新增子包必须同时具备独立技术子能力名称、自身输入输出、实际调用方和维护职责。调用方必须能通过明确入口使用而不穿透其他子能力内部，依赖单向，共同定义有唯一所有者，并能指出本次解决的实际耦合。仅按类型类别分组不成立，仍围绕同一定义和生命周期工作的类继续同包。拆包不自动要求新增接口或 Maven 模块。

实现清单记录准确能力和包名、自建依据、新增/修改/复用/合并/删除类型、命名职责、输入输出与可见性、资源所有者及并发、部分成功和未知副作用、超时/批次/队列或 TTL、资源字典、实际观测与验证。复用已有需求或设计文档，不为每个组件新建一套报告。

## ARCH-009：中间件与观测落点

### 技术接入原则
<!-- rule id=ARCH-009.common phase=design on=technical,integration needs=ARCH-006 -->

按实际职责选择小节，产品名称仅用于识别对应的技术能力。接入多种能力时分别核验。根据 ARCH-006 定位职责，拟自建类型时先按 ARCH-008 判断是否成立，再按 ARCH-007 命名。具体技术契约由入口选择专项。仅订正配置值无需重做组件规划。

未列产品按实际职责及自建条件接入，使用项目版本对应的官方资料核实兼容性及 API。验收时记录实际落点、验证结果与依据，不引入项目未使用的技术栈。

### 存储与检索
<!-- rule id=ARCH-009.storage phase=design on=sql,datasource,mysql,mongo,search,storage,join,mybatis,index,table,statement,migration,conflict,replica,outbox needs=ARCH-009.common -->

| 类别与技术范围 | 接入及自建实现位置 | 必须按实际用途核验 |
| --- | --- | --- |
| MySQL、PostgreSQL、Oracle、SQL Server、TiDB、OceanBase 等关系型存储 | 仓储/DAO 使用既有框架。只在有自建路由、协调或恢复时建对应技术组件 | 实际方言、数据源、事务、条件写、路由与恢复 |
| MongoDB | 业务文档归仓储适配器，公共技术机制归 mongodb，集合名归 constant | 文档身份、索引、更新条件、实际事务范围、批次部分失败和清理 |
| Cassandra、HBase、DynamoDB、Couchbase 等 | 对应适配使用实际客户端，独立技术机制归所属技术包，不伪装成关系型 Mapper | 分区/键设计、读取一致性、条件写与实际原子范围 |
| Elasticsearch、OpenSearch、Solr 等搜索 | 业务文档和 DSL 归适配，公共技术操作归对应技术包 | 文档身份、映射、稳定分页、部分失败、同步顺序、重建及新鲜度 |
| Milvus、Qdrant、Weaviate、pgvector 等向量检索 | 业务检索与过滤口径归领域契约/适配器，仅自建公共技术机制归所属组件 | 向量维度、距离语义、索引更新、租户过滤、删除传播与检索时限 |
| S3、MinIO、OSS、COS 与文件存储 | 文件业务归 Port 适配。相同协议的公共机制归 objectstorage，不按厂商复制包装 | 权限、签名有效期、流关闭、分片/批次失败、校验和清理 |

### 缓存
<!-- rule id=ARCH-009.cache phase=design on=cache,redis,local-cache,redis-write,redis-connection,redis-recovery needs=ARCH-009.common -->

| 类别与技术范围 | 接入及自建实现位置 | 必须按实际用途核验 |
| --- | --- | --- |
| Redis、Memcached | 适配器使用受管客户端。自建原子或协调能力归对应组件 | 序列化、容量、期限、原子性、回源及故障出口 |
| Caffeine、Guava 本地缓存 | 库和配置优先，确需共同维护的加载/刷新/失效机制归 localcache | 实例独立性、容量、刷新失败、失效与并发 |

### 消息与调度
<!-- rule id=ARCH-009.messaging phase=design on=mq,producer,consumer,job,xxl,recovery-job,streams,kafka,rabbit,rocket,outbox needs=ARCH-009.common -->

| 类别与技术范围 | 接入及自建实现位置 | 必须按实际用途核验 |
| --- | --- | --- |
| Kafka、RabbitMQ、RocketMQ、Redis Streams、Pulsar、NATS 等消息 | 发送适配使用客户端，业务消费在 trigger.listener。自建确认/恢复归所属组件 | 确认、部分成功、幂等、顺序、重试耗尽、重放及资源保留 |
| XXL-JOB、Quartz、ElasticJob、PowerJob 等调度 | 业务入口在 trigger.job。纯技术任务在实际负责该能力的组件 | 注册、执行身份、分片、幂等、批次中断、真实结果与停机 |

Redis Streams 默认与其他 Redis 自建实现同在 component.redis，名称由类和方法表达。只有满足 ARCH-008 的真实子能力边界时才建立 stream 子包。连接复用不混淆缓存失效与消息确认/保留语义。

### 服务接入与治理
<!-- rule id=ARCH-009.service phase=design on=external-service,rpc,service-governance,registry,cloud,client needs=ARCH-009.common -->

| 类别与技术范围 | 接入及自建实现位置 | 必须按实际用途核验 |
| --- | --- | --- |
| Nacos、Apollo、Consul、Spring Cloud Config 等 | 配置/发现沿用框架。只补自动配置未覆盖的技术扩展 | 环境隔离、启用后必填、刷新原子性、有效快照和发现过期 |
| Dubbo、gRPC、HTTP、Feign、厂商 SDK | 提供方归 trigger，出站归业务适配。共享完整技术协议才提取组件 | 认证签名、总时限、错误翻译、幂等及未知结果 |
| Sentinel、Resilience4j 等治理 | 入站保护在入口，出站保护在基础设施。只自建实际框架扩展 | 速率/并发/熔断区别、规则范围、降级语义及恢复 |

### 协调与分布式事务
<!-- rule id=ARCH-009.coordination phase=design on=coordination,distributed-tx needs=ARCH-009.common -->

| 类别与技术范围 | 接入及自建实现位置 | 必须按实际用途核验 |
| --- | --- | --- |
| ZooKeeper、etcd 等协调 | 成熟客户端优先，自建协调归所属组件 | 会话、租约、失去所有权、陈旧执行、认证及恢复 |
| Seata、事务消息、CDC 等 | 按已选一致性方案接入，相应组件承担技术恢复 | 实际参与资源、回查、重复、丢失、补偿及唯一主投递方案 |

### 运行时扩展
<!-- rule id=ARCH-009.runtime phase=design on=runtime,component,dynamic,concurrent needs=ARCH-009.common -->

| 类别与技术范围 | 接入及自建实现位置 | 必须按实际用途核验 |
| --- | --- | --- |
| 线程池、异步与上下文传播 | 受管执行器优先，必要 TaskDecorator 等扩展归 concurrent | 容量、拒绝、超时、中断、上下文恢复和关闭 |
| 注解、反射注册与插件执行 | 实际自建机制归 tool 等确定能力包。读 PAT-002、DIST-001 | 描述与执行定义一致、注册拒绝非法签名、调用后失败和副作用 |
| 全应用错误码 | 契约仍归 types、领域拒绝仍归 domain，应用目录能力归 errorcode | 元数据先筛选、命名空间、唯一性、启动拒绝及文档同源 |

### 观测组织
<!-- rule id=ARCH-009.observation phase=design on=logging,mdc,log-output,metrics,tracing needs=ARCH-009.common -->

日志输出处理归 component.logging。指标、追踪、自定义传播与导出扩展归 component.observation。线程执行边界的 MDC/上下文装饰器归 component.concurrent。仅有依赖、Agent 参数、配置或部署变化时不建 Java 类，不默认创建 prometheus/grafana/jaeger/zipkin/skywalking 等产品包。

| 内容 | 放置与判定 |
| --- | --- |
| 自建日志编码、脱敏与框架输出扩展 | logging，按 LOG-001 保留安全正文与定位结构 |
| 自定义指标绑定、Observation 约定/处理、传播或导出扩展 | observation，先确认框架与选定 Agent 已有覆盖，再按 ARCH-008 创建 |
| TaskDecorator 等线程执行扩展 | concurrent，捕获快照，finally 恢复执行前上下文 |
| 观测 Bean 及自有参数 | infrastructure.config/config.property，不在组件内配置 |
| Prometheus 采集/告警、Grafana 仪表盘、Collector、日志采集及 APM 部署 | 部署资源或既定平台，配置文件执行 CFG-003、OPS-001、OPS-002 |

核验敏感信息不可见且能定位故障、上下文正确传播、没有重复采集、指标基数受控和告警语义正确。业务成功计数依赖实际结果，技术组件不加载聚合推断业务成功。指标、日志、追踪各自的运行规则由运维专项维护。

优先在已有入口或适配器根据用例真实结果观测。只有用例内部可见的事实，先复用已存在的事件或观察点。若现有契约无法表达，技术设计先明确事实、提交时点、契约、调用方及依赖，不让 case 直接引用 component，也不为每个指标增加领域 Port 或单独的 `XxxMetrics` 类。共享完整记录流程仍须满足 ARCH-008。

## ARCH-010：存量技术类型归属
<!-- rule id=ARCH-010 phase=design on=full,legacy,refactor+component,refactor+adapter needs=ARCH-006 check=architecture -->

按本次范围列出已有技术类型、实际调用方、输入输出、状态所有者及框架注册点。全量重构包含尚未改动的实现。按生产代码的职责决定去留，不能沿用旧包名推断归属。

1. **区分业务与技术。** 领域规则和用例编排分别归 domain、case。依赖领域语义的映射、供应商专属调用和具体业务操作的对外适配归所属适配器。去掉具体业务名和领域模型后仍能独立定义输入、执行、失败与生命周期的机制，按 ARCH-006、ARCH-008 判定。注册或执行机制与被注册的业务实现分别判定。只有一个调用方时，独立协议或框架扩展也能满足拆类条件。多个调用方共享同一业务逻辑时，该逻辑仍归业务所有者。
2. **检验独立性。** 对行为实现核对 ARCH-008 的成立依据。模型、注解、接口及资源定义按各自规则核对。框架注册、反射、配置和序列化引用均计入使用证据。仅查不到直接调用不足以证明可删除。
3. **决定操作。** 混合职责先按边界分开。可由所属类型直接承担的局部逻辑内联，同义职责合并，纯转发且无独立契约的层次移除。需独立保留的类型在归属正确时复用，否则移动并同步命名。清理失去用途的包，禁止为保留旧路径新增一层转发。

**验收**　对照原有能力及实际差异，逐项核对保留、拆分、内联、合并、移动或删除的依据。核验生产与测试包路径、依赖方向、可见性和框架发现结果。对迁移前后的调用契约、正常结果、拒绝和失败行为做回归。涉及注册时验证目标无遗漏、无重复，启停条件仍生效。未经授权的外部兼容性变化列为待确认项。

## 参考

- [KafkaTemplate 消息发送](https://docs.spring.io/spring-kafka/reference/kafka/sending-messages.html)，已有生产者封装，技术恢复与业务发布边界由本规范定义。
- [Micrometer Observation](https://docs.micrometer.io/micrometer/reference/observation.html)、[OpenTelemetry Java Agent](https://opentelemetry.io/docs/zero-code/java/agent/)，已有观测抽象与自动采集，采用项目实际兼容版本，不固定为文档展示的最新版本。

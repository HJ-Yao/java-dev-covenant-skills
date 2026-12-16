# 模块、分包与依赖

## 目录

- [七模块职责](#arch-001七模块职责)
- [依赖与契约](#arch-002依赖与契约)
- [包职责](#arch-003包职责)
- [入口和装配](#arch-004入口和装配)
- [技术基线](#arch-005技术基线)
- [组件与资源边界](#arch-006组件与资源边界)

## ARCH-001：七模块职责

**条件**：新建工程或调整模块边界。新项目固定下列模块。用户明确要求优先；普通需求只调整本次涉及的代码，局部或全量重构按用户明确的范围执行本规范，不以沿用旧结构保留范围内的冲突写法。迁移范围会影响本次实现但尚未确定时，说明影响并确认范围，继续无依赖工作。已明确允许破坏性改造时，不生成旧名称别名或双轨实现。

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

| 模块 | 允许的本项目依赖 |
| --- | --- |
| types | 无 |
| api | types |
| domain | types |
| case | domain、types |
| infrastructure | domain、types |
| trigger | api、case、domain、types |
| app | 按实际装配使用其他模块 |

**执行**：只声明直接使用的依赖。父 POM 的 dependencyManagement 管版本，不代表自动引入依赖。禁止循环依赖和依赖偶然传递的类型。

- trigger 构造领域输入、读取领域结果时可引用 domain 类型，但业务行为调用只经过 case。
- case 不使用外部 API DTO、DAO、SDK 和 infrastructure 实现。
- domain 不依赖 Spring、Servlet、MyBatis、Redis、MQ、外部服务 DTO。无框架纯计算库按工具库专题处理。
- infrastructure 只在外部服务适配器内引用对方发布的 api/client，禁止依赖本服务 api。
- infrastructure 不引用 trigger 或 case 的类型；trigger 不引用 infrastructure。入口配置在所属 trigger 协议中注册本模块组件，基础设施配置只装配允许依赖的类型，执行 CFG-001。
- 不同领域上下文不直接穿透内部模型和服务。跨上下文编排在 case；领域需要隔离的能力经 Port 适配。
- 公共类型不作为搬运业务模型、绕过依赖方向的共享区。

### 外部 Java 服务制品

调用其他服务时，infrastructure 可以依赖对方发布的 api/client。外部 DTO 在对应 adapter.<context>.port 适配器内映射为本领域类型，不进入 domain 或 case 签名。

## ARCH-003：包职责

api、domain、case 按业务在前、职责在后组织；trigger、infrastructure 按技术职责在前、业务在后组织。业务入口、adapter 和 dao 按下表细分所属上下文；跨领域 case 使用 workflow 分组。types 按公共用途组织，不放领域专属类型。全局 Config 与技术 component 不强行归入业务上下文；component 内业务资源通过 RES-002 的类名前缀区分，不再建立业务子包。仅在下列位置已有类或本次需要新增类时建立包。

| 位置 | 内容 |
| --- | --- |
| `app.Application` | 启动主类 |
| `api.<context>`、`api.<context>.dto` | 对外接口及 DTO |
| `api.response` | 对外响应和分页协议 |
| `trigger.http.controller.<context>` | HTTP 入口 |
| `trigger.http.assembler.<context>` | 按 OBJ-003 判定的 HTTP 输入输出映射 |
| `trigger.http.filter`、`trigger.http.interceptor`、`trigger.http.exception` | Servlet 过滤、MVC 拦截、MVC 全局异常响应（`GlobalExceptionHandler`） |
| `trigger.rpc.<context>` | 独立 RPC Provider |
| `trigger.listener.<broker>.<context>` | 业务消费入口及第三方入站消息结构 |
| `trigger.listener.<technology>.<context>` | 需要触发业务用例的技术通知入口；命名及创建条件见 MSG-001 |
| `trigger.job.<context>` | 调度入口 |
| `usecase.<context>.<capability>`、`usecase.<workflow>.<capability>` | 单领域用例、跨领域流程用例；复合输入的所有权执行 OBJ-001 |
| `usecase.<context>.<capability>.assembler`、`usecase.<workflow>.<capability>.assembler` | 满足映射提取条件的用例内部组合映射 |
| `domain.<context>.model.aggregate/entity/valobj` | 聚合根、实体和值对象 |
| `domain.<context>.model.command/query` | 该领域拥有的复合内部输入 |
| `domain.<context>.service`、`domain.<context>.service.impl` | `IXxxDomainService` 接口、`XxxService` 实现；策略、链、树执行 PAT-001 |
| `domain.<context>.adapter.repository/port` | 内部需求方声明的契约 |
| `domain.<context>.event/enums/constant` | 不可变领域事实、业务枚举和局部常量 |
| `domain.<context>.exception`、`domain.<context>.exception.enums` | `XxxBizException` 与领域 `XxxErrorCodeEnum`，执行 ERR-001 |
| `infrastructure.adapter.<context>.assembler` | 满足 OBJ-003 提取条件的 `<Concept>Assembler` |
| `infrastructure.adapter.<context>.repository` | 仓储实现 |
| `infrastructure.adapter.<context>.port` | 外部能力适配实现 |
| `infrastructure.dao.<context>.mapper` | MyBatis `I<Concept>Mapper` 接口，不叠加 Dao 转发接口 |
| `infrastructure.dao.<context>.po` | 单表持久化模型 |
| `infrastructure.dao.<context>.param` | 数据库 SelectParam、UpdateParam、DeleteParam；不再按操作拆子包 |
| `trigger.http.config`、`trigger.http.config.property` | HTTP 入站装配 `XxxConfig` 与自有 `XxxProperties` |
| `trigger.rpc.config`、`trigger.rpc.config.property` | RPC 提供方装配 `XxxConfig` 与自有 `XxxProperties` |
| `trigger.job.config`、`trigger.job.config.property` | 调度入口装配 `XxxConfig` 与自有 `XxxProperties` |
| `trigger.listener.<broker>.config`、`trigger.listener.<broker>.config.property` | 消费入口装配 `XxxConfig` 与自有 `XxxProperties` |
| `infrastructure.config` | 基础设施、出站客户端及领域服务装配的 `XxxConfig`，不按技术拆子包 |
| `infrastructure.config.property` | 基础设施自有 `XxxProperties`，不继续按组件拆子包 |
| `infrastructure.component.<technology>` | 实际需要自建的技术操作、协议及恢复实现 |
| `infrastructure.component.<technology>.key` | 具名 Key/路径生成器，按 RES-002 创建 |
| `infrastructure.component.<technology>.constant` | 固定技术资源标识，按 RES-002 创建 |
| `infrastructure.component.<technology>.<Purpose>Job` | 满足 JOB-005 的纯技术调度 Handler |
| `types.exception` | `IErrorCode`、`BaseException`、`BizException`、`SystemException` |
| `types.enums` | `GlobalErrorCodeEnum`、`FailureCategoryEnum` |
| `types.util` | 与具体业务及框架无关的公共纯工具 |
| `types.model` | 实际需要且与领域无关的泛型内部结果，如统一 PageResult |

业务规则、Redis Key、SQL 和 SDK 处理不能因“公共”而放入 app 或 types。

DAO 入参和返回类型分别按 DB-004、DB-005 判定。

## ARCH-004：入口和装配

HTTP、RPC、MQ、Job 可调用同一个 case。

case 可直接加载聚合、执行行为并保存，也可直接调用 domain 声明的 Port。领域服务的创建按 DDD-002 判定；没有具体独立规则的转发流程保留在 case。

HTTP 与 RPC 复用同一 Java 契约且参数、结果、失败语义一致时，Controller 可实现 `I<Xxx>Service`；协议行为不同则在各自入口适配同一 case，不能强行合并协议处理。

只服务 HTTP 的操作不为形式强制增加对外 Java 服务接口；需要正式发布或复用 Java 契约时才增加。契约定义与 Spring MVC 注解位置按项目确定的框架版本核对。

入口装配与属性绑定归 trigger 对应协议的 config/config.property，基础设施及出站适配装配归 infrastructure.config/config.property，具体执行 [CFG-001](configuration-and-logging.md#cfg-001配置类与参数)。app 主类保留启动、扫描及 CFG-001 允许的属性登记，不声明业务 `@Bean` 或另建 Config。domain 保持纯 Java；case、Controller 和其他入口通过容器组件注册并构造器注入。starter 已提供所需 Bean 时复用自动配置。验证实际启动、Mapper 和 Properties 加载，不为注册组件增加反向依赖。

## ARCH-005：技术基线

实现前记录实际 JDK、Maven、Spring Boot/Cloud/Alibaba、客户端、数据库驱动和插件版本，核对兼容关系。存量项目不顺带升级；新项目先确定可运行组合。

按以下顺序解决尚未确定的技术选择：

1. 用户明确要求优先于本 skill 和已有项目决策；存量差异与迁移按 ARCH-001 的普通需求或授权重构范围处理，不默认迁移，也不拒绝已授权迁移。
2. 没有基线文档但可从构建、配置和运行代码确定的，记录实际事实，不能把缺文档当作缺技术选择。
3. 新项目必须确定 JDK/Boot、构建、事实数据库、迁移方式、JSON 与接口协议；Cloud、MQ、缓存等仅在需求涉及时选择。先给兼容且最小的技术方案，已有授权可完成常规可逆选择；没有授权的重大部署/资源变化不执行。
4. 缺少业务语义、可靠性目标或平台限制而无法选择时，问具体问题，继续无依赖工作，不猜测；版本兼容可由官方资料查明，不把所有技术细节反问用户。

基线优先维护已有设计；新项目的集中记录使用 `docs/architecture/technology-baseline.md`，至少包含已选版本、自动配置和定制边界、查询/分页协议、事务和可靠消息方案、失败分类与超时预算、配置源、验证命令。组件未启用写明未启用，不预建其配置和类。日常变更只更新相关选择，不重走全量选型。

同步消息确认见 MSG-004，可靠投递见 TX-001。团队未规定数值的阈值按业务目标和组件约束写入基线。

新增依赖记录使用模块和用途，版本集中管理。

**验证**：Maven 构建与依赖树、包级依赖检查、启动装配测试；API 契约不带运行应用实现依赖，domain 不被客户端类型污染。

## ARCH-006：组件与资源边界

component 按实际技术命名，例如 redis、kafka、rabbitmq、rocketmq、elasticsearch、mongodb、zookeeper。仅引入依赖和修改配置即可接入时，不创建组件类或空包。需要自有技术协议、资源管理、确认或恢复行为时，才创建实现。SDK 已覆盖目标操作时，适配器直接使用受管客户端，不叠加同参数同结果的转发类。

业务适配在 adapter.<context>.repository 或 adapter.<context>.port 中维护业务映射、查询 DSL 和领域失败翻译；提取的映射归 adapter.<context>.assembler。对应私有协议/文档模型随适配实现组织，只有独立映射结构确实需要时才建模型类。第三方框架要求的 Client 接口归所属适配包，不再要求 gateway 包。

component 允许包含上下文的技术资源名称及生成规则，其定义执行[资源管理](resource-management.md#res-002组件内名称定义)。组件技术实现及名称生成器可引用 types 和第三方技术库，不引用 domain、case、trigger 或本服务 api。业务适配负责将领域值转换为组件所需参数。组件的 key/constant 包内直接放类，不按上下文继续拆包。纯技术调度入口及技术 DAO 的引用例外执行 [JOB-005](scheduling-and-coordination.md#job-005纯技术恢复调度)。

infrastructure Config 可以引用本模块组件、Properties 及装配所需的领域契约，component 不反向引用 Config 或 Properties；Config 向组件传入已有标量、配置快照或客户端，不机械生成参数模型。component 不自行建立 config 子包。入口与基础设施共同使用的 MQ 资源名以统一配置为事实源；trigger 不导入 component 的常量或生成器。涉及入口通知的注册执行 CFG-001，不在 app 增加装配类。

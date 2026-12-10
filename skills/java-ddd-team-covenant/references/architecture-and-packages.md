# 模块、分包与依赖

## 目录

- [七模块职责](#arch-001七模块职责)
- [依赖与契约](#arch-002依赖与契约)
- [包职责](#arch-003包职责)
- [入口和装配](#arch-004入口和装配)
- [技术基线](#arch-005技术基线)
- [组件与资源边界](#arch-006组件与资源边界)

## ARCH-001：七模块职责

**条件**：新建工程或调整模块边界。新项目固定下列模块；存量项目先记录与既有结构的差异，普通需求不触发全量迁移。

| Maven 模块 | Java 根包 | 职责 |
| --- | --- | --- |
| `xxx-app` | `<base>.app` | 启动、装配、运行配置、资源加载 |
| `xxx-api` | `<base>.api` | 对外服务接口及其请求响应契约 |
| `xxx-trigger` | `<base>.trigger` | HTTP/RPC/MQ/Job 入站适配 |
| `xxx-case` | `<base>.usecase` | 用例编排 |
| `xxx-domain` | `<base>.domain` | 模型、规则、内部能力契约 |
| `xxx-infrastructure` | `<base>.infrastructure` | 持久化、中间件和外部系统适配 |
| `xxx-types` | `<base>.types` | 不依赖具体业务和框架的公共基础类型 |

`<base>.usecase` 对应 Maven 的 `xxx-case` 模块。Java 包段使用 `usecase`，因为 `case` 是关键字。

`<base>`、`<context>`、`<capability>` 是命名占位符，分别替换为项目根包、已建模的上下文与能力名，不创建字面同名目录。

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
- infrastructure 不引用 trigger 或 case 的类型。框架通过 app 注册回调触发入口不构成反向编译依赖。
- 不同领域上下文不直接穿透内部模型和服务。跨上下文编排在 case；领域需要隔离的能力经 Port 适配。
- 公共类型不作为搬运业务模型、绕过依赖方向的共享区。

### 外部 Java 服务制品

调用其他服务时，infrastructure 可以依赖对方发布的 api/client。外部 DTO 在对应 adapter.port 适配器内映射为本领域类型，不进入 domain 或 case 签名。

## ARCH-003：包职责

仅在下列位置已有类或本次需要新增类时建立包。

| 位置 | 内容 |
| --- | --- |
| `app.Application` | 启动主类 |
| `app.config` 及已有入口配置包 | 引用 trigger/case 的跨模块装配及启动集成 |
| `api.<context>`、`api.<context>.dto` | 对外接口及 DTO |
| `api.response` | 对外响应和分页协议 |
| `trigger.http.controller.<context>` | HTTP 入口 |
| `trigger.http.assembler.<context>` | 按 OBJ-003 判定的 HTTP 输入输出映射 |
| `trigger.http.filter`、`trigger.http.interceptor`、`trigger.http.exception` | Servlet 过滤、MVC 拦截、MVC 全局异常响应（`GlobalExceptionHandler`） |
| `trigger.rpc.<context>` | 独立 RPC Provider |
| `trigger.listener.<broker>.<context>` | 业务消费入口及第三方入站消息结构 |
| `trigger.listener.<technology>.<context>` | 需要触发业务用例的技术通知入口；命名及创建条件见 MSG-001 |
| `trigger.job.<context>` | 调度入口 |
| `usecase.<context>.<capability>` | 具体用例类及实际需要的跨域 model |
| `usecase.<context>.<capability>.assembler` | 满足映射提取条件的用例内部组合映射 |
| `domain.<context>.model.aggregate/entity/valobj` | 聚合根、实体和值对象 |
| `domain.<context>.model.command/query` | 该领域拥有的复合内部输入 |
| `domain.<context>.service` | 领域服务直接放在此包，业务策略、链、树的子包见 PAT-001 |
| `domain.<context>.adapter.repository/port` | 内部需求方声明的契约 |
| `domain.<context>.event/enums/errorcode/constant` | 领域事实、枚举、错误码和局部常量 |
| `infrastructure.adapter.repository.<context>` | 仓储实现 |
| `infrastructure.adapter.port.<context>` | 外部能力适配实现 |
| `infrastructure.dao.<context>` | DAO 接口 |
| `infrastructure.dao.<context>.po` | 单表持久化模型 |
| `infrastructure.dao.<context>.param` | 数据库 SelectParam、UpdateParam、DeleteParam；不再按操作拆子包 |
| `infrastructure.config` | 基础设施 Configuration 和自有 Properties，直接放类，不按技术拆子包 |
| `infrastructure.component.<technology>` | 实际需要自建的技术操作、协议及恢复实现 |
| `infrastructure.component.<technology>.key` | 具名 Key/路径生成器，按 RES-002 创建 |
| `infrastructure.component.<technology>.constant` | 固定技术资源标识，按 RES-002 创建 |
| `infrastructure.component.<technology>.<Purpose>Job` | 满足 JOB-005 的纯技术调度 Handler |
| `types.error/exception/util` | 公共错误契约、异常和纯公共工具 |
| `types.model` | 实际需要且与领域无关的泛型内部结果，如统一 PageResult |

业务规则、Redis Key、SQL 和 SDK 处理不能因“公共”而放入 app 或 types。

DAO 入参和返回类型分别按 DB-004、DB-005 判定。

## ARCH-004：入口和装配

HTTP、RPC、MQ、Job 可调用同一个 case。

case 可直接加载聚合、执行行为并保存。只有出现实体和值对象均无法承担的业务决策时才增加领域服务。

HTTP 与 RPC 复用同一 Java 契约且参数、结果、失败语义一致时，Controller 可实现 `I<Xxx>Service`；协议行为不同则在各自入口适配同一 case，不能强行合并协议处理。

只服务 HTTP 的操作不为形式强制增加对外 Java 服务接口；需要正式发布或复用 Java 契约时才增加。契约定义与 Spring MVC 注解位置按项目确定的框架版本核对。

基础设施 Bean 由 infrastructure.config 装配，引用 trigger/case 的跨模块装配由 app 负责。starter 已提供所需 Bean 时复用自动配置，缺失时补入对应既有配置类。按启动类的扫描根包显式导入未覆盖的组件、Mapper 和 Properties，并验证应用启动后能解析这些依赖。

## ARCH-005：技术基线

实现前记录实际 JDK、Maven、Spring Boot/Cloud/Alibaba、客户端、数据库驱动和插件版本，核对兼容关系。存量项目不顺带升级；新项目先确定可运行组合。

按以下顺序解决尚未确定的技术选择：

1. 用户明确要求及已有项目决策直接沿用；与本 skill 不同的存量结构记录差异，本次不迁移。
2. 没有基线文档但可从构建、配置和运行代码确定的，记录实际事实，不能把缺文档当作缺技术选择。
3. 新项目必须确定 JDK/Boot、构建、事实数据库、迁移方式、JSON 与接口协议；Cloud、MQ、缓存等仅在需求涉及时选择。先给兼容且最小的技术方案，已有授权可完成常规可逆选择；没有授权的重大部署/资源变化不执行。
4. 缺少业务语义、可靠性目标或平台限制而无法选择时，问具体问题，继续无依赖工作，不猜测；版本兼容可由官方资料查明，不把所有技术细节反问用户。

基线优先维护已有设计；新项目的集中记录使用 `docs/architecture/technology-baseline.md`，至少包含已选版本、自动配置和定制边界、查询/分页协议、事务和可靠消息方案、失败分类与超时预算、配置源、验证命令。组件未启用写明未启用，不预建其配置和类。日常变更只更新相关选择，不重走全量选型。

同步消息确认见 MSG-004，可靠投递见 TX-001。团队未规定数值的阈值按业务目标和组件约束写入基线。

新增依赖记录使用模块和用途，版本集中管理。

**验证**：Maven 构建与依赖树、包级依赖检查、启动装配测试；API 契约不带运行应用实现依赖，domain 不被客户端类型污染。

## ARCH-006：组件与资源边界

component 按实际技术命名，例如 redis、kafka、rabbitmq、rocketmq、elasticsearch、mongodb、zookeeper。仅引入依赖和修改配置即可接入时，不创建组件类或空包。需要自有技术协议、资源管理、确认或恢复行为时，才创建实现。SDK 已覆盖目标操作时，适配器直接使用受管客户端，不叠加同参数同结果的转发类。

业务适配在 adapter.repository 或 adapter.port 的所属上下文中维护业务映射、查询 DSL 和领域失败翻译。对应私有协议/文档模型随适配实现组织，只有独立映射结构确实需要时才建模型类。第三方框架要求的 Client 接口归所属适配包，不再要求 gateway 包。

component 允许包含上下文的技术资源名称及生成规则，其定义执行[资源管理](resource-management.md#res-002组件内名称定义)。组件技术实现及名称生成器可引用 types 和第三方技术库，不引用 domain、case、trigger 或本服务 api。业务适配负责将领域值转换为组件所需参数。组件的 key/constant 包内直接放类，不按上下文继续拆包。纯技术调度入口及技术 DAO 的引用例外执行 [JOB-005](scheduling-and-coordination.md#job-005纯技术恢复调度)。

config 可以引用本模块组件及装配所需的领域契约，component 不反向引用 config。配置向组件传递所需值或受管客户端，不为传参机械生成新的参数模型。涉及入口通知的跨模块连接由 app 完成。

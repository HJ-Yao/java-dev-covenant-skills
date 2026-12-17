# 配置、XML、日志、指标与追踪

## 目录

- [配置类与参数](#cfg-001配置类与参数)
- [HTTP 配置范围](#cfg-002http-配置范围)
- [YML 和 XML](#cfg-003yml-和-xml)
- [日志责任](#log-001日志责任)
- [日志落地与容量](#log-002日志落地与容量)
- [指标与追踪](#obs-001指标与追踪)

## CFG-001：配置类与参数

项目自有 Config 按装配职责归属：入站协议归 trigger，基础设施与出站适配归 infrastructure。domain、case、types 不放 Spring 装配或属性绑定类。app 保留启动、扫描及下文允许的属性登记，不声明业务 `@Bean` 或另建 Config。测试专用装配仅在 `src/test/java` 中，不能打入生产制品。Java Config 的位置不改变 app 承载运行配置文件的职责。

| 职责 | 固定命名与归属 |
| --- | --- |
| HTTP MVC、CORS、拦截器和参数解析器 | `trigger.http.config.WebConfig`；自有参数在 `trigger.http.config.property.WebProperties` |
| Spring Security HTTP 安全链与过滤器注册 | `trigger.http.config.SecurityConfig`；自有参数在 `trigger.http.config.property.SecurityProperties` |
| Sa-Token HTTP 拦截与路由认证 | `trigger.http.config.SaTokenConfig`；自有参数在 `trigger.http.config.property.SaTokenProperties` |
| Dubbo 提供方暴露及入站定制 | `trigger.rpc.config.DubboProviderConfig`；自有参数在 `trigger.rpc.config.property.DubboProviderProperties` |
| XXL-JOB 执行器及 Handler 发现 | `trigger.job.config.XxlJobConfig`；自有参数在 `trigger.job.config.property.XxlJobProperties` |
| 本地定时任务调度注册 | `trigger.job.config.SchedulingConfig`；自有参数在 `trigger.job.config.property.SchedulingProperties` |
| Kafka 消费容器、订阅及确认策略 | `trigger.listener.kafka.config.KafkaConsumerConfig`；自有参数在 `trigger.listener.kafka.config.property.KafkaConsumerProperties` |
| RabbitMQ 消费容器、入站队列绑定及确认策略 | `trigger.listener.rabbitmq.config.RabbitMqConsumerConfig`；自有参数在 `trigger.listener.rabbitmq.config.property.RabbitMqConsumerProperties` |
| RocketMQ 消费订阅及入口生命周期 | `trigger.listener.rocketmq.config.RocketMqConsumerConfig`；自有参数在 `trigger.listener.rocketmq.config.property.RocketMqConsumerProperties` |
| Redis Streams 消费容器与订阅 | `trigger.listener.redis.config.RedisStreamConsumerConfig`；自有参数在 `trigger.listener.redis.config.property.RedisStreamConsumerProperties` |
| 数据源、事务、Redis/ES 连接、共享线程池、出站 HTTP/Dubbo 客户端、MQ 生产端及领域服务装配 | `infrastructure.config.<Component>Config`；自有参数在 `infrastructure.config.property.<Component>Properties` |
| 自有 starter 自动装配 | `infrastructure.config.<Component>AutoConfig`，按框架实际支持方式注册 |
| 业务配置的纯领域含义 | domain 内已有模型或 VO，不带 Spring 绑定注解或 Config 后缀 |

表中名称规定实际需要自建时的位置，不要求生成整套类型。选定 Spring Security 不自动引入 Sa-Token。共享连接及认证状态存储仍归 infrastructure，HTTP 安全接入归 trigger.http；Dubbo 消费方与提供方分别按出站和入站归属。框架已提供的 Properties 不复制。

每个 config 包按组件拆类，仅建立 property 属性子包，不继续按技术或业务拆分。自有装配类以 Config 结尾，不使用 Configuration 后缀；第三方框架已有类及注解名不改。Properties 名称对应实际配置前缀和组件，禁止 Property、Config 混代绑定类。

component 的能力包、命名和自建条件执行 ARCH-006 至 ARCH-008，不在 component 内另建 config/property。组件不引用自有 Properties，Config 向其传入已有标量、必要快照或受管客户端；框架原生配置类型不伪装成项目 Properties。

### 创建和绑定条件

先检查 starter 自动配置和已有配置。标准连接、客户端超时、序列化等可由框架属性完成时，只改 YML 与相关基线，不新增 Config、Properties、Factory 或客户端。仅存在实际装配缺口才补 Bean 或扩展同组件 Config；只有应用自有参数才创建或复用 Properties，不复制 Redis/Kafka 等框架属性体系。

应用自有参数统一通过 `@ConfigurationProperties` 绑定、构造器注入。禁止在业务代码或 Config 中使用 `Environment#getProperty()`、系统属性 API、`System.getenv()` 或零散 `@Value` 硬编码读取配置键。框架内部解析不属于应用散读；第三方自动配置按其契约工作。

同一组件、同一配置前缀的自有字段收敛到一个 Properties，字段数量不触发拆类。属于不同组件，或具有独立启停与绑定校验条件时才拆分；不为每个超时、批次或重试字段创建属性类。

Properties 不加 `@Configuration` 或为注册而加 `@Component`。已有组件 Config 时使用 `@EnableConfigurationProperties` 登记；可关闭组件只由其生效条件内的 Config 注册，关闭时不创建或校验专属必填属性。始终启用且没有对应 Config 的属性，在 app 主类使用 `@EnableConfigurationProperties` 登记，不为此新增空 Config。已有扫描方式仅在能排除可关闭组件的无条件注册且验证通过时保留。同一类型只选一条注册路径。Config 说明组件装配范围；Properties 说明前缀、启用条件及用途，类型注释均执行 COM-003。

每个自有字段记录含义、单位、约束、默认值与必填条件。已启用组件所必需的 API Key、地址等无默认值配置必须由使用者提供，缺失、空白或非法时阻止启动；不能用测试凭据或假地址兜底。可选字段必须说明缺省语义，不能只凭没有默认值判定所有字段必填。需要默认值时集中在 Properties 字段初始化，不在 Config、业务代码或多个 YML 中复制兜底。默认使用支持字段默认值的绑定方式；已有不可变绑定方式需验证其默认契约，不为默认值改成重复常量。框架自带参数沿用框架默认及文档，不复制进自有属性。

在属性类或装配阶段用已确认的校验体系验证必填、范围、跨项约束，非法配置阻止相关应用就绪。生产凭据、环境地址及关键运行条件不提供测试值或静默兜底。Config 只创建 Bean、组装依赖、做配置转换及技术配置校验，不执行日常业务规则、流程或业务异常兜底。技术客户端和线程池有明确所有者及关闭顺序。

### 跨模块装配路径

- domain 保持纯 Java，领域服务由 infrastructure.config 按领域接口装配；不在 domain 添加 Spring 注解。
- case 使用 `@Service` 等既定组件注册并构造器注入；不为注册增加接口，不让 infrastructure 引用 case 类。
- Controller、Advice、Filter、Interceptor、Provider、业务 Consumer/Listener 和 Job 由所属 trigger 配置或组件扫描注册；Config 可以直接引用本模块入口实现，不使用字符串类名反射或为注册新增转发接口。不重复注册同一过滤器或监听入口。
- app 主类扫描项目根包或导入实际需要的 trigger/infrastructure 配置。Mapper、Properties 和声明式客户端使用各自实际扫描机制；不能只做组件扫描就宣称都已加载。
- 技术通知到业务 Listener 使用已有框架回调或事件契约连接。没有可用契约且必须增加跨模块连接时，先列明编译依赖与所需语义，经技术设计确定真正的契约；禁止字符串类名反射、反向依赖或只转发包装绕过边界。

资源名称、TTL、容量及生命周期同时执行 [RES-003](resource-management.md#res-003生成器与配置来源)。每项记录覆盖来源、敏感性、刷新和生效时机。动态配置整体校验后原子替换；失败保留上一有效快照并告警，不发布半套状态。

共享连接通过框架现成类型注入入口配置，不为取得连接令 trigger 编译依赖 infrastructure。消费与发送共同使用的资源名执行 RES-002，以统一配置为事实源；框架消费注解支持的配置占位符属于协议注册，不属于业务散读，不能借此散布其他配置键。

**验证**：实际启动并取得所需 Bean，确认 Properties 只注册一次、默认值与覆盖有效、启用后必填缺失或非法会失败、关闭组件不要求其凭据、case 和入口可发现，trigger/infrastructure 没有相互编译依赖，domain 无 Spring 依赖。

## CFG-002：HTTP 配置范围

| 内容 | 位置与职责 |
| --- | --- |
| Servlet Filter | `trigger.http.filter`：请求链和上下文，不承载领域规则 |
| MVC Interceptor | `trigger.http.interceptor`：需要 HandlerMethod 或接口注解的行为 |
| MVC 异常响应 | `trigger.http.exception.GlobalExceptionHandler`，执行 ERR-002 |
| MVC 注册和定制 | `trigger.http.config.WebConfig`：CORS、拦截器、转换器、参数解析器等，可直接注册本模块入口组件 |
| 服务器端口、连接和请求上限 | app 运行配置文件 |
| 第三方 HTTP 调用 | infrastructure.adapter.<context>.port 所属适配，infrastructure.config 装配超时、TLS、连接池 |

认证由既定安全入口管理，Filter 注册范围、公开路径、CORS 允许列表显式配置。全局异常处理器和 Filter 实现留在 trigger，不因 Config 迁移而搬到 infrastructure。

## CFG-003：YML 和 XML

通用文本 UTF-8、LF、末尾换行。注释解释含义、单位或原因，不只翻译键名。

项目自有 YAML 配置文件统一 `.yml`，应用、环境、Compose、Prometheus 和规则文件不得混用 `.yaml`。存量迁移同步文件名、导入、挂载、启动参数、脚本和文档。第三方工具要求不可更改的固定名称属于其外部契约，明确登记范围，不复制出第二份同义配置；扩展名选择不是 YAML 语法限制。

- 两空格缩进、无 Tab、无重复键，同层对齐。行内键值使用 `key: value`；分组键使用 `key:` 后换行缩进，不能把分组写法误判为缺少行内空格。
- 键、枚举值和类型按所属工具契约使用，禁止任意转换大小写。自有键为 kebab-case，第三方键保持官方含义。
- 有空格、冒号、井号、控制字符或会产生类型歧义的字符串使用双引号，按 YAML 正确转义反斜线、引号和换行；不把表达式或数字强制改成字符串。
- 每个配置项上方有简短中文用途注释，包括父级、叶键和列表映射键；缩进对齐，必要时说明单位和生效条件。
- 自有配置按项目名、组件、参数组织，相关项相邻；spring、server、management 等框架根前缀不嵌入项目名前缀。
- 应用使用 `application.yml` 保存公共配置；实际存在环境差异时增加 `application-dev.yml`、`application-prod.yml` 等，不创建空环境文件，不通过注释切换环境。
- 默认值与必填条件按 CFG-001；开发可用非敏感默认值，已启用组件所必需的生产敏感或环境强相关参数缺失必须启动失败。秘密由环境或配置中心注入，不能在 YML、POM、镜像层写死。
- Spring 可用 `api-key: "${SERVICE_API_KEY:}"` 表示待注入，但空值不得绕过生产必填校验。没有默认值时使用实际支持的必填占位形式。Compose 插值和 Prometheus 原生配置分别按工具契约，不能照搬 Spring 语法。

XML 使用四空格及正确 namespace/DTD/schema，不因排版改变 CDATA 或文本语义。

| 文件 | 必须核对 |
| --- | --- |
| Maven POM | 父子坐标、版本管理、直接依赖、插件配置和生命周期 |
| MyBatis XML | namespace、方法 id、参数名、映射、空条件、实际加载工厂 |
| 日志 XML | app 资源唯一有效入口、门面与实现、分级过滤、重复输出、轮转及环境差异 |

Mapper XML 随 DAO 位于 infrastructure 的 `src/main/resources/mybatis/mapper/<context>`，app 在运行配置中指定 classpath 加载路径；多数据源由各自 SqlSessionFactory 限定范围。SQL 只有一份，不为测试复制 XML，不让 infrastructure 测试依赖 app。存量路径按 ARCH-001 的本次迁移范围处理。SQL 与 namespace 见 [DB-002](database.md#db-002仓储与-sql)，字段映射见 [MYSQL-006](database.md#mysql-006xml-与结果映射)。

**验证**：配置解析、实际绑定、覆盖及失效场景；实际 SqlSessionFactory 加载 Mapper 并执行修改涉及的映射。仅文本语法通过不能证明装配完成。

## LOG-001：日志责任

应用运行端统一 SLF4J 门面与 Logback 实现，业务代码不直接调用日志实现类。二方库及公共组件仅依赖 SLF4J API，不绑定实现。排除重复 provider、旧 log4j12 等冲突依赖；保留经确认的单向桥接，不能把 spring-jcl 当作第二个日志实现误删。

| 级别 | 场景 | 动作 |
| --- | --- | --- |
| ERROR | 核心流程中断、系统故障、未预期错误或恢复耗尽 | 完整堆栈和必要上下文，进入对应告警规则 |
| WARN | 请求参数错误、未预期回退、非核心依赖超时、计划内可恢复故障 | 安全原因、次数及恢复动作，观察或低优先级告警 |
| INFO | 关键事实、状态变更及确定业务拒绝 | 业务标识、code、结果；业务拒绝不打印堆栈 |
| DEBUG | 临时诊断、受限的中间结果 | 生产默认关闭，排查时有期限开启 |
| TRACE | 极细的技术执行追踪 | 仅专项排查启用，仍受容量及脱敏限制 |

正常采用已声明默认值不逐次 WARN，重试成功不自动成为异常告警。可预期余额不足、业务资格拒绝和参数校验失败不记 ERROR。协议响应的实际分级执行 ERR-002。

日志字段统一 `log`，使用 SLF4J `{}` 占位符。禁止 `+` 拼接、`printStackTrace()`、`System.out.println()` 输出业务信息。昂贵序列化受级别判断或惰性机制保护；占位符不会阻止参数表达式先执行。

同一异常由最终负责边界记录一次完整堆栈，下层只翻译时保留 cause、不重复打印。不可恢复且当前边界负责处理的系统异常记录上下文和 Throwable，不仅输出 message。预期拒绝只记安全 code/message。禁止默认序列化整请求、响应、聚合、消息、全量集合和二进制报文。

密码、密钥和 Token 完全不输出，不保留首尾片段。必要个人信息经统一脱敏后记录，不输出手机号、证件、银行卡和地址原值。DEBUG、TRACE 同样执行。循环内禁止逐项 INFO 及以上日志，收集结果后在循环外输出有上限的汇总及失败标识；系统失败由负责边界汇总记录，不为减日志吞掉失败。

完整堆栈指经过脱敏的异常定位结构，不授权输出原始异常文本。日志输出端在写文件、标准输出或发送采集平台之前，统一处理正文、结构化字段及 Throwable 的 message、cause、suppressed；保留异常类型、栈帧和原因链关系。复用既有日志平台或成熟组件的脱敏能力，缺失时在技术组件中统一实现，不为每个业务创建编码器。

脱敏处理敏感值，必须保留安全事件名称、traceId、允许记录的业务标识、耗时、错误码和诊断正文；不能把全部普通日志替换成固定占位文本，也不能在通用编码器中硬编码少数业务日志模板、某个领域前缀或事件名称的白名单。只有具体文本包含未能安全处理的高风险内容时才整段隐藏该文本，仍保留类型、栈帧及其他安全字段；不直接修改原 Throwable 掩盖 cause。采集端脱敏只能补充保护，不能保护已经写出的本地原文。

在所有实际日志出口同时验证两类断言：正文、MDC、异常原因链及 suppressed 的测试敏感值不可见；普通诊断正文、允许记录的业务标识、traceId、耗时和异常定位结构仍可检索。只断言“不含秘密”不能证明日志可用于排障。

### 上下文与传播

所有日志格式包含时间、级别、线程、traceId、userId、bizType 和类名；尚无业务上下文的启动日志及无用户任务使用 `-`，不伪造身份。已有追踪系统时，以当前有效追踪上下文为来源，按该系统协议校验并提取上游链路，MDC 仅用于日志展示；不能覆盖有效追踪 ID。未接入追踪系统时，由入口通过既定生成器建立一次请求标识并写入 MDC；没有有效标识才生成，异常处理器只读取。响应及后续 HTTP/RPC/MQ 使用同一标识，不平行创建另一套 requestId。客户端任意字段不能作为可信用户身份。

文本布局示意：`时间 级别 线程 [traceId,userId,bizType] 类名 - 内容`；结构化日志使用同名字段。响应 traceId 与本次日志一致。

线程池、异步和调度使用已有上下文传播器或 TaskDecorator，提交时捕获所需快照，执行结束在 finally 恢复执行前上下文；进入前无值时清除。请求入口也清理或恢复 MDC，覆盖正常、异常和提前返回；不清空仍属于外层调用的上下文。反应式场景使用对应上下文桥接，不能假设 ThreadLocal 自动跨调度器。

审计是有存储、权限、可靠性和保留要求的独立业务能力，不以普通日志充当可靠审计。

## LOG-002：日志落地与容量

文件输出默认 `info.log` 仅收 INFO/WARN，`error.log` 仅收 ERROR，使用明确级别过滤，不能因阈值配置让 ERROR 再进入 info.log。DEBUG/TRACE 临时启用时指定受限诊断出口，不改变两个主文件的级别契约。容器使用可采集的挂载或采集平台接入这些输出，不无目的重复写文件和标准输出。

同时按天与按大小滚动，默认保留 15 天；单文件大小、总容量、目录权限、采集和磁盘满行为写入技术基线。敏感业务的保留要求覆盖默认期限，不能只配天数而无总容量。

高并发使用 AsyncAppender 时明确队列容量、满队列时的阻塞或丢弃策略、关键错误保护和停机刷新期限。不能声称开启异步后必然不阻塞且不丢日志。可靠审计不依赖可能丢弃的异步日志队列。

## OBS-001：指标与追踪

复用既定 Micrometer/Actuator 体系；采集、告警规则与业务埋点分别维护。新增能力按实际行为覆盖成功、失败、延迟、积压或恢复指标。

代码与部署位置执行 [ARCH-009 观测组织](architecture-and-packages.md#观测组织)：日志输出在 component.logging，指标/追踪扩展在 component.observation，线程上下文装饰器在 component.concurrent；装配和自有属性仍在 infrastructure.config/config.property。仅标准采集、Agent 参数或仪表盘变更不创建组件类，不为每个观测产品、每条指标或每个用例建立包装。

- 标签有限可控，不使用 userId、orderId、messageId 等高基数值；HTTP 路径使用路由模板。
- HTTP、RPC、MQ、Job 按协议传播或建立追踪；trace 来源经过边界校验，不能因缺失用户身份制造假用户。
- 采集端点限制访问；存活和就绪语义分开，不因无关下游故障无限重启。
- 告警包含影响、阈值依据、去重/抑制、负责人和动作，不把每条预期拒绝升级为系统告警。

Prometheus 文件、挂载和 config.file 一致，采集与规则分别验证；不假设会展开 Spring 环境变量。

## 参考

- [Spring Boot 外部配置](https://docs.spring.io/spring-boot/reference/features/external-config.html)
- [Javadoc 自定义标签](https://docs.oracle.com/en/java/javase/17/docs/specs/man/javadoc.html)
- [阿里巴巴日志规约](https://alibaba.github.io/p3c/异常日志/日志规约.html)
- [阿里云 SDK 使用指南](https://help.aliyun.com/zh/ada/developer-reference/sdk-usage-guide)：异常信息输出前脱敏，避免异常消息携带请求参数。
- [LoongCollector 脱敏处理器](https://github.com/alibaba/loongcollector/blob/main/docs/cn/plugins/processor/native/processor-desensitize-native.md)：采集侧集中脱敏的能力参考，不能替代应用落盘前保护。
- [Prometheus 埋点实践](https://prometheus.io/docs/practices/instrumentation/)

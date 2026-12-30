# Spring 装配、配置绑定与文件格式

## 目录

- [配置归属](#配置归属)、[创建和绑定条件](#创建和绑定条件)、[默认值与校验](#默认值与校验)、[类型命名](#类型命名)
- [组件注册](#组件注册)、[动态刷新](#动态刷新)、[装配验证](#装配验证)
- [HTTP 配置范围](#cfg-002http-配置范围)
- [文本约定](#文本约定)、[YML 文件](#yml-文件)、[XML 文件](#xml-文件)

## CFG-001：配置类与参数

### 配置归属
<!-- rule id=CFG-001.owner phase=design on=assembly,properties,config-type,refresh -->

沿用项目已确定的装配位置。分别识别入站协议、出站客户端和共享基础设施。Java Config 和应用运行配置文件各自按其职责管理。测试专用装配仅在 `src/test/java` 中，不能打入生产制品。纯领域模型或 VO 表达配置的业务含义，不带 Spring 绑定注解或 Config 后缀。

先检查 starter 自动配置和已有配置。标准连接、客户端超时、序列化等可由框架属性完成时，只改 YML 与相关基线，不新增 Config、Properties、Factory 或客户端。仅存在实际装配缺口才补 Bean 或扩展同组件 Config；只有应用自有参数才创建或复用 Properties，不复制 Redis/Kafka 等框架属性体系。

Config 只创建 Bean、组装依赖、做配置转换及技术配置校验，不执行日常业务规则、流程或业务异常兜底。技术客户端和线程池有明确所有者及关闭顺序。

### 创建和绑定条件
<!-- rule id=CFG-001.binding phase=code on=properties needs=CFG-001.owner -->

应用自有参数统一通过 `@ConfigurationProperties` 绑定、构造器注入。禁止在业务代码或 Config 中使用 `Environment#getProperty()`、系统属性 API、`System.getenv()` 或零散 `@Value` 硬编码读取配置键。框架内部解析不属于应用散读；第三方自动配置按其契约工作。

同一组件、同一配置前缀的自有字段收敛到一个 Properties，字段数量不触发拆类。属于不同组件，或具有独立启停与绑定校验条件时才拆分；不为每个超时、批次或重试字段创建属性类。

Properties 不加 `@Configuration` 或为注册而加 `@Component`。已有组件 Config 时使用 `@EnableConfigurationProperties` 登记；可关闭组件只由其生效条件内的 Config 注册，关闭时不创建或校验专属必填属性。始终启用且没有对应 Config 的属性，在应用主类使用 `@EnableConfigurationProperties` 登记，不为此新增空 Config。已有扫描方式仅在能排除可关闭组件的无条件注册且验证通过时保留。同一类型只选一条注册路径。Config 说明组件装配范围；Properties 说明前缀、启用条件及用途，类型注释均执行 [COM-003](java-comments.md#com-003创建者与日期)。

### 默认值与校验
<!-- rule id=CFG-001.defaults phase=code on=properties needs=CFG-001.binding -->

每个自有字段记录含义、单位、约束、默认值与必填条件。已启用组件所必需的 API Key、地址等无默认值配置必须由使用者提供，缺失、空白或非法时阻止启动；不能用测试凭据或假地址兜底。可选字段必须说明缺省语义，不能只凭没有默认值判定所有字段必填。需要默认值时集中在 Properties 字段初始化，不在 Config、业务代码或多个 YML 中复制兜底。默认使用支持字段默认值的绑定方式；已有不可变绑定方式需验证其默认契约，不为默认值改成重复常量。框架自带参数沿用框架默认及文档，不复制进自有属性。

在属性类或装配阶段用已确认的校验体系验证必填、范围、跨项约束，非法配置阻止相关应用就绪。生产凭据、环境地址及关键运行条件不提供测试值或静默兜底。

### 类型命名
<!-- rule id=CFG-001.names phase=code on=properties,config-type needs=CFG-001.owner check=java -->

自有装配类以 `Config` 结尾，不使用 `Configuration` 后缀。绑定类名称对应配置前缀和组件，统一以 `Properties` 结尾。第三方已有类型和注解名保持原样。每个装配类只负责所属组件。

| 装配职责 | 装配类 | 自有属性类 |
| --- | --- | --- |
| HTTP MVC、CORS、拦截器和参数解析器 | `WebConfig` | `WebProperties` |
| Spring Security HTTP 安全链与过滤器注册 | `SecurityConfig` | `SecurityProperties` |
| Sa-Token HTTP 拦截与路由认证 | `SaTokenConfig` | `SaTokenProperties` |
| Dubbo 提供方暴露及入站定制 | `DubboProviderConfig` | `DubboProviderProperties` |
| XXL-JOB 执行器及 Handler 发现 | `XxlJobConfig` | `XxlJobProperties` |
| 本地定时任务调度注册 | `SchedulingConfig` | `SchedulingProperties` |
| Kafka 消费容器、订阅及确认策略 | `KafkaConsumerConfig` | `KafkaConsumerProperties` |
| RabbitMQ 消费容器、入站队列绑定及确认策略 | `RabbitMqConsumerConfig` | `RabbitMqConsumerProperties` |
| RocketMQ 消费订阅及入口生命周期 | `RocketMqConsumerConfig` | `RocketMqConsumerProperties` |
| Redis Streams 消费容器与订阅 | `RedisStreamConsumerConfig` | `RedisStreamConsumerProperties` |
| 数据源、事务、Redis/ES 连接、共享线程池、出站 HTTP/Dubbo 客户端、MQ 生产端及领域服务装配 | `<Component>Config` | `<Component>Properties` |
| 自有 starter 自动装配 | `<Component>AutoConfig` | — |

上表仅用于确定需要自建的类型名。选定 Spring Security 不自动引入 Sa-Token。Dubbo 提供方和消费方分别按入站和出站装配。共享连接及认证状态存储与 HTTP 安全接入分开装配。自有 starter 使用框架支持的自动装配注册。

### 组件注册
<!-- rule id=CFG-001.beans phase=code on=assembly,properties,config-type,refresh needs=CFG-001.owner -->

- Config 传入已有标量、必要快照或受管客户端，技术组件不引用自有 Properties。框架原生配置类型沿用框架契约。
- 业务编排按项目既定方式注册，例如 `@Service`。不为注册创建接口，纯领域服务按接口在容器边界装配。
- Controller、Advice、Filter、Interceptor、Provider、业务 Consumer/Listener 和 Job 由所属入口配置或组件扫描注册。可直接引用本模块入口实现，不重复注册同一过滤器或监听入口。
- 启动类扫描项目根包或导入实际所需配置。Mapper、Properties 和声明式客户端使用各自实际扫描机制，不能只做组件扫描就宣称全部加载。
- 技术通知到业务 Listener 使用已有框架回调或事件契约连接。没有可用契约且必须增加跨模块连接时，先列明编译依赖与所需语义，经技术设计确定真正的契约；禁止字符串类名反射、反向依赖或只转发包装绕过边界。

资源名称、TTL、容量及生命周期按项目已登记的唯一来源绑定。每项记录覆盖来源、敏感性、刷新和生效时机。

共享连接通过框架现成类型注入入口配置，遵守既有模块依赖。消费与发送共同使用的资源名来自同一配置。框架消费注解支持的配置占位符用于协议注册，不能借此散布其他配置键。

### 动态刷新
<!-- rule id=CFG-001.refresh phase=code on=refresh needs=CFG-001.beans -->

动态配置整体校验后原子替换。失败保留上一有效快照并告警，不发布半套状态。分别验证合法变更生效、非法变更保留旧快照，核对观察到的完整配置版本。

### 装配验证
<!-- rule id=CFG-001.test phase=test on=assembly,properties,config-type,refresh needs=CFG-001.beans check=tests -->

按实际启用条件启动应用或对应测试上下文，核对所需 Bean、编排和入口已发现，Properties 只注册一次，禁用组件不注册且不要求专属凭据。对照绑定结果核验默认值与覆盖值，验证启用后必填缺失、空白或非法时启动失败。记录生效条件、实际依赖和结果，配置解析或只检查注解不能证明装配成功。

## CFG-002：HTTP 配置范围
<!-- rule id=CFG-002 phase=code on=http,security -->

| 内容 | 职责 |
| --- | --- |
| Servlet Filter | 请求链和上下文，不承载领域规则 |
| MVC Interceptor | 需要 HandlerMethod 或接口注解的行为 |
| MVC 异常响应 | `GlobalExceptionHandler`，执行 [ERR-002](exception-handling.md#err-002边界处理) |
| MVC 注册和定制 | `WebConfig` 注册 CORS、拦截器、转换器、参数解析器，可直接注册本模块入口组件 |
| 服务器端口、连接和请求上限 | 应用运行配置文件 |
| 第三方 HTTP 调用 | 出站适配器使用客户端，出站配置装配超时、TLS、连接池 |

认证由既定安全入口管理。Filter 注册范围、公开路径、CORS 允许列表显式配置。HTTP 全局异常处理器和 Filter 留在入口，不随出站配置迁移。

## CFG-003：YML 和 XML

### 文本约定
<!-- rule id=CFG-003.common phase=code on=config,yml,xml,pom -->

通用文本 UTF-8、LF、末尾换行。注释解释含义、单位或原因，不只翻译键名。秘密由环境或配置中心注入，不能在 YML、POM、镜像层写死。

**验证**：使用实际消费配置的工具检查配置解析、绑定、覆盖与失效路径。仅文本语法通过不能证明装配完成。

### YML 文件
<!-- rule id=CFG-003.yml phase=code on=yml needs=CFG-003.common -->

项目自有 YAML 配置文件统一 `.yml`，应用、环境、Compose、Prometheus 和规则文件不得混用 `.yaml`。存量迁移同步文件名、导入、挂载、启动参数、脚本和文档。第三方工具要求不可更改的固定名称属于其外部契约，明确登记范围，不复制出第二份同义配置；扩展名选择不是 YAML 语法限制。

- 两空格缩进、无 Tab、无重复键，同层对齐。行内键值使用 `key: value`；分组键使用 `key:` 后换行缩进，不能把分组写法误判为缺少行内空格。
- 键、枚举值和类型按所属工具契约使用，禁止任意转换大小写。自有键为 kebab-case，第三方键保持官方含义。
- 有空格、冒号、井号、控制字符或会产生类型歧义的字符串使用双引号，按 YAML 正确转义反斜线、引号和换行；不把表达式或数字强制改成字符串。
- 每个配置项上方有简短中文用途注释，包括父级、叶键和列表映射键；缩进对齐，必要时说明单位和生效条件。
- 自有配置按项目名、组件、参数组织，相关项相邻；spring、server、management 等框架根前缀不嵌入项目名前缀。
- 应用使用 `application.yml` 保存公共配置；实际存在环境差异时增加 `application-dev.yml`、`application-prod.yml` 等，不创建空环境文件，不通过注释切换环境。
- 应用默认值与必填条件按 [CFG-001](#默认值与校验) 执行。开发可用非敏感默认值，已启用组件所必需的生产敏感或环境强相关参数缺失必须启动失败。
- Spring 可用 `api-key: "${SERVICE_API_KEY:}"` 表示待注入，但空值不得绕过生产必填校验。没有默认值时使用实际支持的必填占位形式。Compose 插值和 Prometheus 原生配置分别按工具契约，不能照搬 Spring 语法。

### XML 文件
<!-- rule id=CFG-003.xml phase=code on=xml,pom needs=CFG-003.common -->

XML 使用四空格及正确 namespace/DTD/schema，不因排版改变 CDATA 或文本语义。

| 文件 | 必须核对 |
| --- | --- |
| Maven POM | 父子坐标、版本管理、直接依赖、插件配置和生命周期 |
| MyBatis XML | namespace、方法 id、参数名、映射、空条件、实际加载工厂 |
| 日志 XML | 应用资源唯一有效入口、门面与实现、分级过滤、重复输出、轮转及环境差异 |

**验证**：MyBatis XML 变更还需验证目标 SqlSessionFactory 实际加载并执行受影响的映射。

## 参考

- [Spring Boot 外部配置](https://docs.spring.io/spring-boot/reference/features/external-config.html)

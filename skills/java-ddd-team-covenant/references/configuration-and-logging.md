# 配置、XML、日志、指标与追踪

## 目录

- [配置类与参数](#cfg-001配置类与参数)
- [HTTP 配置范围](#cfg-002http-配置范围)
- [YAML 和 XML](#cfg-003yaml-和-xml)
- [日志责任](#log-001日志责任)
- [指标与追踪](#obs-001指标与追踪)

## CFG-001：配置类与参数

| 职责 | 固定命名与归属 |
| --- | --- |
| 基础设施 Bean 装配 | `infrastructure.config.<Technology>Configuration` |
| 基础设施自有参数绑定 | `infrastructure.config.<Purpose>Properties` |
| 引用 trigger/case 的跨模块装配 | app 的既定配置位置 |
| starter 自动装配 | `XxxAutoConfiguration` |
| 业务规则配置数据 | domain 内按业务语义命名，不套 Spring 后缀 |

新装配类不使用 Config 后缀。配置类不执行日常业务，也不收纳工具函数。技术客户端在 infrastructure.config 装配，操作和协议适配在本模块；生命周期明确且只关闭自己拥有的资源。config 包下直接放类，不按技术拆子包。app 加载外部配置并扫描或导入这些配置。

先检查 starter 自动配置和已有配置。标准连接、序列化或线程参数可通过官方配置完成时，只修改 YAML/基线，不新建 Configuration、Properties 或 Factory。仅缺失的装配行为才增加 Bean 或扩展现有配置；只有应用自有且不属于框架的成组参数才增加自有 Properties。不复制已有 Redis/Kafka 属性体系，也不无故覆盖自动配置导致默认行为失效。

资源名称、TTL、容量及生命周期相关配置同时执行[资源定义与配置来源](resource-management.md#res-003生成器与配置来源)。每个自有参数记录键、含义、类型、单位、默认值、范围、必填性、敏感性、刷新方式与生效时机。成组绑定 Properties，启动校验必填和范围，不散落大量 @Value。

基础配置与环境差异分开，明确配置源覆盖顺序。稳定容量参数可直接写 YAML；环境地址、凭据和必要开关由环境/配置管理提供，不把所有固定值都抽成环境变量。

动态配置先校验整体，再原子替换有效快照；刷新失败保留明确的上一有效配置并报警，不发布半套状态。生产缺失配置不能回退测试地址、账号或 mock 资金操作。

## CFG-002：HTTP 配置范围

| 内容 | 位置与职责 |
| --- | --- |
| Servlet Filter | `trigger.http.filter`：请求链和上下文，不承载领域规则 |
| MVC Interceptor | `trigger.http.interceptor`：需要 HandlerMethod 或接口注解的行为 |
| MVC 异常响应 | `trigger.http.exception.GlobalExceptionHandler` |
| MVC 注册和定制 | `app.config.web`：CORS、拦截器、转换器、参数解析器等 |
| 服务器端口、连接和请求上限 | app 外部配置 |
| 第三方 HTTP 调用 | infrastructure.adapter.port 对应适配，infrastructure.config 装配客户端超时、TLS、连接池 |

认证放在安全入口，Filter 注册范围和 CORS 允许列表显式配置。

## CFG-003：YAML 和 XML

通用文本 UTF-8、LF、末尾换行。注释解释含义、单位或原因，不能只翻译键名。

YAML：两空格、无 Tab、无重复键；新增统一 `.yaml`，工具要求固定名称时例外；存量改名同步所有引用。自有键用 kebab-case，第三方键按官方契约；类型歧义字符串加引号。

项目维护的 YAML 文件中，每个配置项上方使用简短清晰的中文 `#` 注释说明用途，包括自有键、第三方键、分组键及列表项中的映射键。应用配置、Compose、Prometheus 等 YAML 均执行此规则。注释与配置项缩进对齐，必要时说明单位或生效条件，不能只重复键名。时间和容量在框架支持时明确单位。参数和环境变量语法由加载该文件的工具决定，不能把 Spring `${...}`、Compose 插值或 Prometheus 原生格式混用。

XML：四空格，使用正确 namespace/DTD/schema，不为了缩进改变 CDATA 或文本语义。

| 文件 | 必须核对 |
| --- | --- |
| Maven POM | 父子坐标、版本管理、直接依赖、插件配置和生命周期 |
| MyBatis XML | namespace、方法 id、参数名、映射、空条件、实际加载工厂 |
| 日志 XML | app 唯一有效入口、重复输出、轮转与环境差异 |

Mapper XML 由 app 的 `resources/mybatis/mapper/<context>` 统一加载；存量项目按既定数据源路径沿用。手写 SQL 的位置、参数和语句格式见 [DB-002](database.md#db-002仓储与-sql)。MySQL 字段、别名和 Java 属性的映射见 [MYSQL-006](database.md#mysql-006xml-与结果映射)。

**验证**：用对应 SqlSessionFactory 加载 Mapper，执行改动涉及的映射。配置项通过项目配置绑定测试验证。

## LOG-001：日志责任

| 场景 | 规则 |
| --- | --- |
| 关键事实成功 | INFO，业务标识、动作、结果 |
| 可预期拒绝 | 有排查价值时记录原因码，默认不打印堆栈、不记 ERROR |
| 计划内重试、短暂失败 | WARN，次数、原因、下一动作；避免告警风暴 |
| 未预期异常、耗尽、恢复失败 | ERROR，必要上下文与完整堆栈 |
| 临时诊断 | DEBUG，生产默认关闭 |

统一 SLF4J 门面和占位符。同次异常传播由最终处理边界记完整堆栈，下层只翻译时不再记录。不能仅打印异常 message 丢失堆栈，也不能只打堆栈丢失业务上下文。

禁止默认序列化整请求、响应、聚合或消息。密码、令牌、密钥不输出，个人信息按字段脱敏。昂贵的序列化不能仅依赖占位符避免执行，应受级别判断或惰性机制保护。

按入口携带 traceId、必要业务标识、messageId、批次、code 和耗时。批处理输出汇总与失败标识，不 INFO 逐条输出全量明细。日志中的成功必须对应真实提交或确认。

异步任务和线程池显式传播所需上下文，结束时恢复/清理，禁止请求信息串到下一任务。技术日志与用户可查看的操作审计分开：后者是有存储、权限、可靠性和保留要求的业务能力。

容器默认结构化标准输出，由采集平台管理；文件部署明确滚动、总容量和保留期限。不要同时输出多份同义日志消耗磁盘。

## OBS-001：指标与追踪

应用复用既定 Micrometer/Actuator 体系；采集配置、告警规则和业务埋点分开管理。新增能力按实际行为覆盖成功、失败、延迟、积压或恢复指标。

- 标签取值有限可控，不使用用户、订单、messageId 等高基数值。
- HTTP 指标使用路由模板，不将每个资源 ID 作为路径标签。
- HTTP、RPC、MQ、Job 按协议传播或建立追踪，来源 trace 信息按边界规则处理。
- 采集端点限制访问；存活和就绪语义分开，不能让无关下游故障触发无限重启。
- 告警包含影响、阈值依据、触发条件、负责人和处理动作；阈值由实际目标确定，不复制示例数字。

Prometheus 文件、挂载和 config.file 一致，采集与规则分别验证；不要假设 Prometheus 会展开 Spring 风格的环境变量。

## 参考

- [Spring Boot 外部配置](https://docs.spring.io/spring-boot/reference/features/external-config.html)
- [阿里巴巴日志规约](https://alibaba.github.io/p3c/异常日志/日志规约.html)
- [Prometheus 埋点实践](https://prometheus.io/docs/practices/instrumentation/)

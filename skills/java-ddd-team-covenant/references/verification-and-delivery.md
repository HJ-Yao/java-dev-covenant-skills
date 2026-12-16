# 验证、部署与制品交付

## 目录

- [行为与架构验证](#ver-001行为与架构验证)
- [测试目录与执行](#ver-003测试目录与执行)
- [完成报告](#ver-002完成报告)
- [部署文件](#ops-001部署文件)
- [配置检查](#ops-002配置检查)
- [发布与恢复](#ops-003发布与恢复)
- [Maven 制品](#ops-004maven-制品)

## VER-001：行为与架构验证

**条件**：新增或修改行为。先找到项目真实构建与测试入口，不新造一套替代现有检查的命令。

| 改动 | 必须覆盖 |
| --- | --- |
| 领域规则 | 正常、拒绝、边界、状态迁移；批量拒绝后状态、集合和待发事件均无部分变更 |
| 并发写入 | 竞争时不变量及胜出结果；版本操作拒绝过期快照，非版本操作的原子条件完整 |
| 幂等 | 重复、并发重复、同键异内容、响应丢失 |
| 仓储/SQL | 实际方言、约束、业务输入与 Mapper 参数隔离、表名与 XxxPO 对应、XML 加载、字段映射、事务及零行更新 |
| 联表读取 | 结果粒度、空关联、去重、一对多分页、总数与稳定排序；不增加同结构中间结果 |
| MQ | 重复、失败、确认、耗尽、重放与恢复 |
| 外部调用 | 调用前解析失败、调用后明确拒绝、已产生副作用后失败、超时未知、错误翻译、幂等保护；无保护重复不得发生 |
| 反射/插件注册 | 描述与绑定执行一致，全部参数可绑定，缺失标注/不支持类型/可选基本类型无默认值在注册时拒绝；仅在本次存在该机制时覆盖 |
| 配置 | 启用后必填缺失/非法失败、关闭组件不要求专属凭据、加载、默认与覆盖、刷新；Properties 不重复注册、Config 归属及实际启动 |
| HTTP 异常 | ERR-002 全矩阵、协议头、字段与具体安全原因、自定义约束及单位/区间、多错误排序/去重/上限、返回值校验失败、traceId、敏感信息、日志级别与堆栈次数 |
| 日志/追踪 | 接续已有追踪上下文；真实出口的秘密不可见，同时安全正文、业务标识、耗时和定位结构可检索；异步上下文恢复 |
| Outbox | 聚合事实经仓储与业务数据同事务登记，回滚、提交后崩溃、稳定消息身份、发送确认与重复恢复 |
| 错误码 | 元数据筛选后加载候选、依赖 JAR 中枚举、无关类缺失可选依赖、命名空间/唯一性、启动拒绝及自动文档产物 |
| 中间件资源 | 字典与代码/配置一致、名称隔离、TTL 及续期、绑定路由、容量与清理，按 RES-004 的实际资源范围验证 |
| 数据迁移 | 存量升级、应用读写兼容及恢复 |
| 部署 | 启动、健康、停止、基本业务和观测 |

只断言调用次数或模拟框架本身不能证明业务正确。涉及多步编排时，断言真实中间结果已到达下一步、关键副作用和最终状态一致；不能用固定的模拟最终成功掩盖中间能力未注册、执行失败或错误结果。关键数据库语义用真实兼容数据库或项目已有容器测试，不能用不兼容内存库推断。

Java 变更还需检查声明 Javadoc、真实作者及 `@date yyyy/MM/dd`、逐参数标签、枚举项、CODE-004 排版和注释同步；注册自定义 date 标签后运行 Javadoc/doclint 与静态规则，不能以生成器语法通过代替描述准确。

架构检查覆盖模块循环、domain 框架隔离、case 不引入 API/技术实现、业务入口不绕 case、跨上下文穿透、infrastructure 不依赖本服务 api 或 trigger/case、trigger 不依赖 infrastructure。入站必需框架参数允许留在 trigger，但不进入 case/domain。Mapper 不接收业务 Command/Query，仓储契约不暴露 PO/数据库 Param/框架对象；Mapper 返回领域只读 VO 是允许的输出依赖，不能误报或据此开放入参。

包级检查覆盖 adapter.<context>.assembler/port/repository、dao.<context>.mapper/po/param、PO 表名推导、无 Dao→Mapper 转发层、跨领域 workflow 不自动创建 domain、Assembler 创建条件与 Bean 名称冲突。component 不引用领域模型或入口类型，生成器不访问存储或执行规则，Config 与组件依赖单向；配置按 CFG-001 归 trigger 对应协议或 infrastructure，属性在各自 config.property。领域服务接口/实现归属和所有自定义接口 I 前缀同样验证。可使用项目既有 ArchUnit 等工具，不为普通变更新建无关框架。

重构前核对实际生效的用户决策、AGENTS、架构基线和 README，列明会影响本次实现的冲突及适用范围。已经授权修订的项目文档直接替换相反条款，不在末尾追加“最新规则”保留两套答案；范围外的上级指引或已安装 skill 不擅自修改，向使用者说明冲突。按 REQ-003 的能力清单逐项验收保留、替换和删除的行为。

纯文档或格式变更检查结构、引用及格式。

## VER-003：测试目录与执行

测试 Java 代码仅在所属模块 `src/test/java`，资源仅在 `src/test/resources`，不放入生产源码或资源，不打入生产 Jar。针对具体类的测试与被测类包名完全一致，不为访问内部成员改成 public，也不额外套 unit/integration 包。

| 类型 | 命名与职责 | 执行 |
| --- | --- | --- |
| 单元测试 | `XxxTest`，被测类名加 Test；不启动 Spring，不访问真实网络/数据库，隔离外部边界；纯领域对象和纯函数不机械 Mock | Maven Surefire，`mvn test` |
| 集成测试 | `XxxIT`，验证真实协作、装配、配置、SQL 或协议；基于实际受测组件命名 | Maven Failsafe，绑定 integration-test 和 verify，`mvn verify` |
| 应用整体集成 | app 测试中以启动类为受测对象，`ApplicationIT` 或项目启动类名加 IT，同启动类包 | 完整 Maven verify，必要资源按真实基线准备 |

Failsafe 不是把类改名 IT 后就自动启用；父构建中实际声明插件及其 executions，不仅在 pluginManagement 写一个未引用配置。Surefire 与 Failsafe 的版本、引擎、include/exclude 与项目实际 JDK 兼容，确保 Test 和 IT 分别执行且总数非意外零。完整验证不只执行 integration-test 阶段，避免跳过资源清理与失败核验。

测试只验证真实行为和本次改变的约束，不只断言注解、关键词或调用次数。付费模型、生产服务和不可控 live 调用单独标记且默认排除；不能将默认跳过的测试记作通过。资源关闭、异常和线程清理覆盖真实执行路径，不写仅镜像实现的无效测试。

Mapper/仓储集成测试归 infrastructure，使用随该模块打包的真实 Mapper XML；不复制 XML 或依赖 app 获得 SQL。app 的 ApplicationIT 验证整体资源加载、扫描和配置装配；按实际 SqlSessionFactory 检查数据源映射，不只做 Java 编译。

## VER-002：完成报告

记录实际变化、复用/合并/删除的能力、关键设计与影响；列出实际工作目录、源码版本或未提交状态、已执行命令、结果、测试数量和未执行原因。静态检查、编译、配置解析、集成测试和业务演练分别说明。

跳过的测试列为未执行。结果必须对应当前受检源码；修改后重跑受影响检查，旧报告不能作为本次通过证据。失败如实保留，不能用上次“全部通过”覆盖当前失败。验证记录复用既有交付文档，不为每次命令新建一套永久报告。

## OPS-001：部署文件

按本次部署的组件选择目录。

```text
docs/dev-ops/
├── docker-compose.yml
├── mysql/migrations/
├── prometheus/prometheus.yml
├── prometheus/rules/
└── <已接入组件>/
```

未使用的组件不创建空目录。Dockerfile 位于约定构建位置，流水线使用同一构建上下文。

- 镜像固定版本，生产制品使用可追溯标识或 digest，不依赖漂移的 latest。
- Dockerfile 明确运行用户、启动命令、JVM 参数和停止信号；凭证不进入构建层。
- 数据目录、备份、网络、端口和卷的权限明确。
- 容器间用服务名，localhost 只指当前容器。
- Compose 的启动顺序不等于可用性；依赖就绪使用 healthcheck 和对应健康条件。
- 指定实际受部署工具支持的资源限制、重启和日志轮转；应用本身也处理依赖断开后的恢复。
- 本地示例与生产差异明确，不直接提升测试账号和 mock 行为到生产。
- 停止时先停止接收新工作，等待或安全交还在途请求、消息和任务，再关闭客户端与线程池。

## OPS-002：配置检查

在实际使用相同版本工具的环境验证。下面命令仅在相应文件实际存在时执行，路径和参数不能原样套入不同项目：

```shell
docker compose -f docs/dev-ops/docker-compose.yml config --quiet
promtool check config docs/dev-ops/prometheus/prometheus.yml
```

对 `docs/dev-ops/prometheus/rules` 中实际存在的每个规则文件执行 `promtool check rules <规则文件>`。无规则时不执行；Shell 不展开通配符时先显式枚举路径，不能把字面 `*.yml` 交给工具当作文件名。

Prometheus 工具默认文件名可能与团队 `.yml` 不同，必须配置实际 config.file、挂载位置及 rule_files 路径。包含引用文件的检查在等价目录环境运行。

解析通过只证明相应配置有效。随后验证实际启动、组件连接、采集目标和关键业务。只读准备任务不因出现部署命令就执行 up 或修改运行环境。

## OPS-003：发布与恢复

中间件资源新增或生命周期变更执行[资源评审、发布与退役](resource-management.md#res-004评审发布与退役)，交付记录包含字典位置与评审状态。数据库与消息变更先确定兼容顺序，再决定应用发布次序。优先扩展兼容结构、部署双版本可工作的应用、迁移数据，最后在既定窗口移除旧结构。

发布方案明确：迁移位置与权限、配置顺序、灰度范围、观察指标、停止放量条件、应用回滚、数据恢复与负责角色。破坏性 DDL 不能假设随镜像回退自动恢复。

验证恢复方案是否真能处理已发生的外部副作用、数据迁移和协议变化。备份恢复、业务补偿、应用回滚是不同动作，必须说明各自作用。

## OPS-004：Maven 制品

正式供其他 Java 服务使用的 API/client 发布到明确制品仓库，不要求服务同仓库。消费者只依赖契约制品，不依赖提供者 app、trigger 或 infrastructure。

仓库地址和解析规则通过项目/组织配置与 settings 管理；凭证通过 settings 的 server 或 CI 凭据注入，server id 与对应仓库 id 匹配，不写 POM 密码。

区分依赖下载仓库、mirror 和发布目标。发布使用确定版本，不覆盖同一 release，也不让生产发布依赖 SNAPSHOT。说明公开契约兼容变化、消费者升级与回退顺序。

## 参考

- [Maven Failsafe 执行与生命周期](https://maven.apache.org/surefire/maven-failsafe-plugin/usage.html)
- [Compose 配置检查](https://docs.docker.com/reference/cli/docker/compose/config/)
- [Compose 启动就绪](https://docs.docker.com/compose/how-tos/startup-order/)
- [Prometheus 检查工具](https://prometheus.io/docs/prometheus/latest/command-line/promtool/)

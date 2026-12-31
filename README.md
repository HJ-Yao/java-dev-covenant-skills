# Java Dev Covenant Skills

**简体中文** | [English](README.en.md)

面向 Java 后端团队的六个 [Agent Skills](https://agentskills.io/specification)。开发业务功能从 `java-ddd-team-covenant` 开始，先确定模型和变更范围，再按需读取专项规则。审查 SQL、排查消息确认或配置监控时，可以直接使用对应专项。

[可用 Skills](#可用-skills) · [快速开始](#快速开始) · [架构概览](#架构概览) · [文档](#文档) · [贡献](#贡献)

## 可用 Skills

| Skill | 适用任务 | 按需配合 |
| --- | --- | --- |
| [`java-ddd-team-covenant`](skills/java-ddd-team-covenant/SKILL.md) | 业务需求、DDD 建模、七模块架构、类与对象转换、事务、资源字典 | 其余五项 |
| [`java-coding-conventions`](skills/java-coding-conventions/SKILL.md) | Java 命名与注释、异常、配置、工具库、测试 | 无 |
| [`java-data-access`](skills/java-data-access/SKILL.md) | 持久化、SQL、MyBatis、数据源、缓存、检索与文档存储 | 编码 |
| [`java-messaging`](skills/java-messaging/SKILL.md) | 消息契约、投递与确认、顺序、重试、死信和重放 | 编码、数据 |
| [`java-service-integration`](skills/java-service-integration/SKILL.md) | 外部服务、RPC、服务治理、分布式事务组件、调度与协调 | 编码、数据、消息 |
| [`java-operations`](skills/java-operations/SKILL.md) | 日志、指标、链路追踪、部署、制品发布与回滚 | 编码 |

最后一列列出任务范围扩大时可能需要的专项。各入口的 `SKILL.md` 写明加载条件，详细规则保存在各自的 `references/`。专项单独使用时遵循目标项目既有架构。

## 快速开始

建议团队一次安装全部六个目录。只做单项任务时可仅安装对应目录，保留其中的 `SKILL.md`、`references/`、`scripts/` 和 `LICENSE`。

脚本使用 Python 3.9+ 标准库，无需安装额外的 CLI 或构建插件。每个 Skill 都能离线读取指定章节。DDD 和编码专项还可核对模块边界、Java 声明与测试报告。检查器使用源码索引，不解析 Java 类型继承或完整 Maven 有效模型。相关契约须结合项目构建人工复核。无法运行脚本时，Agent 直接阅读对应章节并说明未验证项。

| 工具 | 项目级目录 | 个人级目录 | 调用示例 |
| --- | --- | --- | --- |
| [Codex](https://learn.chatgpt.com/docs/build-skills) | `<项目>/.agents/skills/` | `~/.agents/skills/` | `$java-ddd-team-covenant` |
| [Claude Code](https://code.claude.com/docs/en/skills) | `<项目>/.claude/skills/` | `~/.claude/skills/` | `/java-data-access` |

```shell
git clone --branch main https://github.com/HJ-Yao/java-dev-covenant-skills.git
cd java-dev-covenant-skills
```

在本仓库根目录执行下方命令，将项目路径替换为实际目录。Claude Code 用户将 `.agents` 改为 `.claude`。个人安装将项目根目录换成用户主目录。

<details>
<summary>Windows / PowerShell</summary>

只安装数据访问时，将 `$skills` 赋值行替换为 `$skills = @(Get-Item -LiteralPath './skills/java-data-access' -ErrorAction Stop)`。

```powershell
& {
    $projectRoot = (Resolve-Path -LiteralPath 'C:\path\to\your-java-project' -ErrorAction Stop).Path
    $toolDirectory = '.agents'
    $skillParent = Join-Path $projectRoot "$toolDirectory/skills"
    $skills = @(Get-ChildItem -LiteralPath './skills' -Directory -Filter 'java-*' -ErrorAction Stop)

    foreach ($skill in $skills) {
        if (Test-Path -LiteralPath (Join-Path $skillParent $skill.Name)) {
            throw "Already installed: $($skill.Name)"
        }
    }
    New-Item -ItemType Directory -Path $skillParent -Force -ErrorAction Stop | Out-Null
    foreach ($skill in $skills) {
        Copy-Item -LiteralPath $skill.FullName -Destination $skillParent -Recurse -ErrorAction Stop
    }
}
```

</details>

<details>
<summary>macOS / Linux / Bash</summary>

只安装数据访问时，将 `skills=(skills/java-*)` 替换为 `skills=(skills/java-data-access)`。

```bash
(
  set -eu
  project_root="/absolute/path/to/your-java-project"
  tool_directory=".agents"
  skill_parent="$project_root/$tool_directory/skills"
  skills=(skills/java-*)
  test -d "$project_root"
  for skill in "${skills[@]}"; do
    test -f "$skill/SKILL.md"
    target="$skill_parent/${skill##*/}"
    if [ -e "$target" ] || [ -L "$target" ]; then
      printf 'Already installed: %s\n' "$target" >&2
      exit 1
    fi
  done
  mkdir -p "$skill_parent"
  cp -R "${skills[@]}" "$skill_parent/"
)
```

</details>

**从旧版升级**时，将已安装的旧目录备份到工具扫描范围之外，再复制同一版本的新目录并重新加载。原先只装 DDD 的用户需要安装全套才能继续使用全部专项。安装命令遇到同名目录会停止。

### 调用示例

```text
$java-ddd-team-covenant 分析并实现订单创建，写入 MySQL，通过 Kafka 可靠通知下游。
```

此任务由 DDD 确定聚合与事务边界，编码、数据访问和消息专项分别约束 Java 实现、落库与投递。若仅分析聚合和业务规则，仅读取 DDD。只审查一条 SQL 的索引时直接调用 `$java-data-access`。

只要求重构项目时，DDD 先审查现有模块和技术能力，再分批实施。指定模块或调用链可以缩小范围。各入口根据对象、操作和影响选择规则，分批读取完整章节，交付前用实际改动复核覆盖范围，并说明验证证据与遗留问题。

跨 Skill 协作由入口指示 Agent 查找并读取已安装的专项。缺少所需专项时，Agent 列出缺项、用途和受阻步骤，先完成其余工作。补装后重新加载，或由使用者明确指定按项目现行规范继续。

### 规则加载与验收

入口根据已确认的任务事实生成一份临时计划，按每条规则声明的条件和前置关系补齐小节。项目扫描只提供候选线索。各阶段只返回尚未确认的正文。源码或范围变化后重新规划，复核证据再交付。

报告分别统计通过、失败、待执行、未验证和不适用。阅读回执仅记录正文接收情况。脚本核对代码结构和测试发现，业务行为与继承契约仍需人工判断。无需额外服务、构建插件或全局命令。

## 架构概览

`java-ddd-team-covenant` 为目标 Java 工程约定七个 Maven 模块：

| 模块 | 职责 |
| --- | --- |
| `app` | 应用启动、运行配置与资源加载 |
| `api` | 对外服务接口、请求响应 DTO 与统一响应契约 |
| `trigger` | HTTP、RPC、消息和任务入口，负责协议适配、可信身份与基础校验 |
| `case` | 用例编排，组织事实读取、领域调用、保存和跨能力协作；Java 包名为 `usecase` |
| `domain` | 领域模型、业务规则，以及 Repository/Port 接口 |
| `infrastructure` | 实现领域契约，适配存储、中间件和外部服务 |
| `types` | 公共基础类型、错误契约与无业务依赖的纯工具 |

### 运行交互

```mermaid
flowchart LR
    entry["HTTP / RPC<br/>MQ / Job"] --> trigger["trigger<br/>协议与身份<br/>校验与映射"]
    trigger --> usecase["case · usecase<br/>事实与领域调用<br/>保存与协作"]
    usecase -->|"调用领域行为和契约"| domain["domain<br/>领域模型<br/>业务规则<br/>Repository 接口<br/>Port 接口"]
    domain -->|"接口调用由注入实现完成"| adapter["infrastructure<br/>仓储实现<br/>外部能力适配"]
    adapter --> databaseAccess["Mapper / Driver<br/>Template"]
    databaseAccess --> database["关系型数据库<br/>MongoDB 等"]
    adapter --> searchAccess["搜索 / 向量<br/>客户端"]
    searchAccess --> search["ES / OpenSearch<br/>向量存储等"]
    adapter --> cacheAccess["缓存客户端"]
    cacheAccess --> cache["Redis<br/>本地缓存等"]
    adapter --> producer["Producer<br/>消息发送客户端"]
    producer --> broker["Kafka / RabbitMQ<br/>RocketMQ 等"]
    adapter --> remoteClient["HTTP / RPC<br/>Client / SDK"]
    remoteClient --> remoteService["外部服务"]
    classDef inbound fill:#e8f5ee,stroke:#3b8061,color:#173d2c
    classDef orchestration fill:#f0eafa,stroke:#8061a6,color:#3f285a
    classDef business fill:#e9f2ff,stroke:#4b78ad,color:#17395f
    classDef technical fill:#fff2df,stroke:#b88642,color:#674516
    classDef outside fill:#f2f4f7,stroke:#8794a5,color:#334155
    class trigger inbound
    class usecase orchestration
    class domain business
    class adapter,databaseAccess,searchAccess,cacheAccess,producer,remoteClient technical
    class entry,database,search,cache,broker,remoteService outside
```

Repository/Port 接口归 Domain，具体实现归 Infrastructure。图中的接口调用在运行时由注入实现执行；源码依赖为 Infrastructure → Domain。数据库、搜索、缓存、消息发布和外部调用按需求接入。

<details>
<summary>查看模块依赖与基础设施分包</summary>

```mermaid
flowchart TB
    app["app<br/>启动与装配"]
    trigger["trigger<br/>入站适配"]
    api["api<br/>公开契约"]
    usecase["case · usecase<br/>用例编排"]
    infrastructure["infrastructure<br/>技术实现"]
    domain["domain<br/>业务规则与契约"]
    types["types<br/>公共基础类型"]
    app -.-> trigger
    app -.-> api
    app -.-> usecase
    app -.-> infrastructure
    app -.-> domain
    app -.-> types
    trigger --> api
    trigger --> usecase
    trigger --> domain
    trigger --> types
    api --> types
    usecase --> domain
    usecase --> types
    infrastructure --> domain
    infrastructure --> types
    domain --> types
    classDef shell fill:#f2f4f7,stroke:#8794a5,color:#334155
    classDef inbound fill:#e8f5ee,stroke:#3b8061,color:#173d2c
    classDef orchestration fill:#f0eafa,stroke:#8061a6,color:#3f285a
    classDef business fill:#e9f2ff,stroke:#4b78ad,color:#17395f
    classDef technical fill:#fff2df,stroke:#b88642,color:#674516
    class app,api,types shell
    class trigger inbound
    class usecase orchestration
    class domain business
    class infrastructure technical
```

箭头表示允许的源码依赖方向；虚线为 app 按装配需要选择的依赖。工程只声明实际使用的直接依赖。

| 基础设施包 | 职责 |
| --- | --- |
| `adapter.<context>` | 实现领域契约，处理业务对象与存储、外部协议的映射 |
| `dao.<context>` | SQL Mapper、单表 PO 与数据库参数 |
| `component.<technology>` | 确需自建的技术能力，按能力归组，包内默认平铺 |
| `config`、`config.property` | 基础设施装配与应用自有参数绑定 |

入站装配归 trigger 对应协议包，基础设施与出站装配归 infrastructure。完整规则见[架构与分包](skills/java-ddd-team-covenant/references/architecture-and-packages.md)。

</details>

## 文档

| 专项 | 详细规范 |
| --- | --- |
| DDD | [需求与建模](skills/java-ddd-team-covenant/references/requirements-and-modeling.md) · [业务不变量](skills/java-ddd-team-covenant/references/business-invariants.md) · [架构与分包](skills/java-ddd-team-covenant/references/architecture-and-packages.md) · [类与转换](skills/java-ddd-team-covenant/references/classes-and-conversions.md) · [领域逻辑与模式](skills/java-ddd-team-covenant/references/domain-and-patterns.md) · [一致性](skills/java-ddd-team-covenant/references/consistency.md) · [资源字典](skills/java-ddd-team-covenant/references/resource-management.md) |
| 编码 | [编码](skills/java-coding-conventions/references/coding-standards.md) · [Java 注释](skills/java-coding-conventions/references/java-comments.md) · [异常与错误码](skills/java-coding-conventions/references/exception-handling.md) · [配置](skills/java-coding-conventions/references/configuration.md) · [工具库](skills/java-coding-conventions/references/libraries.md) · [测试](skills/java-coding-conventions/references/testing.md) |
| 数据 | [持久化与映射](skills/java-data-access/references/persistence.md) · [MySQL](skills/java-data-access/references/mysql.md) · [数据源](skills/java-data-access/references/datasource.md) · [Redis](skills/java-data-access/references/redis.md) · [本地缓存](skills/java-data-access/references/local-cache.md) · [Elasticsearch](skills/java-data-access/references/elasticsearch.md) · [MongoDB](skills/java-data-access/references/mongodb.md) |
| 消息 | [消息契约](skills/java-messaging/references/messaging.md) · [Kafka](skills/java-messaging/references/kafka.md) · [RabbitMQ](skills/java-messaging/references/rabbitmq.md) · [RocketMQ](skills/java-messaging/references/rocketmq.md) · [Redis Streams](skills/java-messaging/references/redis-streams.md) |
| 集成 | [外部服务](skills/java-service-integration/references/external-services.md) · [Spring Cloud](skills/java-service-integration/references/spring-cloud.md) · [服务治理](skills/java-service-integration/references/service-governance.md) · [分布式事务](skills/java-service-integration/references/distributed-transaction.md) · [调度](skills/java-service-integration/references/scheduling.md) · [协调](skills/java-service-integration/references/coordination.md) |
| 运维 | [日志](skills/java-operations/references/logging.md) · [指标与追踪](skills/java-operations/references/observability.md) · [部署](skills/java-operations/references/deployment.md) · [发布](skills/java-operations/references/release.md) |

## 贡献

通过 [Issues](https://github.com/HJ-Yao/java-dev-covenant-skills/issues) 反馈问题或提出建议，参与修改请阅读[贡献指南](CONTRIBUTING.md)。

## 许可证

本仓库及独立安装目录采用 [MIT License](LICENSE)。

# Java Dev Covenant Skills

**简体中文** | [English](README.en.md)

面向 Java 后端开发的团队规范 skill 集合，帮助 Agent 在需求分析、领域建模、设计、编码和审查中遵循一致的约定，明确类的职责、命名、位置、对象转换和验证条件。

各 skill 按 [Agent Skills 格式](https://agentskills.io/specification) 独立组织，以 `SKILL.md` 为入口，按任务读取 `references` 中的详细规范。

[可用 Skills](#可用-skills) · [快速开始](#快速开始) · [架构概览](#架构概览) · [文档](#文档) · [贡献](#贡献)

## 可用 Skills

| Skill | 适用范围 |
| --- | --- |
| [Java DDD 团队开发规范](skills/java-ddd-team-covenant/SKILL.md) | Java、Maven、Spring 项目的需求分析、DDD 建模、开发、重构与代码审查 |

## 快速开始

复制完整的 `skills/java-ddd-team-covenant` 目录，保留 `SKILL.md`、`references` 和 `LICENSE`。团队使用时安装到项目目录。

| 工具 | 项目级位置 | 个人级位置 | 显式调用 |
| --- | --- | --- | --- |
| Codex | `<项目>/.agents/skills/java-ddd-team-covenant` | `~/.agents/skills/java-ddd-team-covenant` | `$java-ddd-team-covenant` |
| Claude Code | `<项目>/.claude/skills/java-ddd-team-covenant` | `~/.claude/skills/java-ddd-team-covenant` | `/java-ddd-team-covenant` |

安装位置与调用方式见 [Codex 官方文档](https://learn.chatgpt.com/docs/build-skills)及 [Claude Code 官方文档](https://code.claude.com/docs/en/skills)。更新时先备份并移出旧安装目录，再复制新版完整目录并重新加载 skill。

```shell
git clone --branch main https://github.com/HJ-Yao/java-dev-covenant-skills.git
cd java-dev-covenant-skills
```

<details>
<summary>Windows / PowerShell 安装命令</summary>

在本仓库根目录打开 PowerShell。将目标路径替换成实际存在的 Java 项目，选择一个工具的目录。

```powershell
$skillSource = (Resolve-Path -LiteralPath './skills/java-ddd-team-covenant').Path
$projectRoot = (Resolve-Path -LiteralPath 'C:\path\to\your-java-project').Path

# Codex 使用 .agents，Claude Code 使用 .claude。
$toolDirectory = '.agents'
$skillParent = Join-Path $projectRoot "$toolDirectory/skills"
$skillTarget = Join-Path $skillParent 'java-ddd-team-covenant'

if (Test-Path -LiteralPath $skillTarget) {
    throw '目标已存在，请先备份并移出旧 skill 目录后再安装。'
}
New-Item -ItemType Directory -Path $skillParent -Force | Out-Null
Copy-Item -LiteralPath $skillSource -Destination $skillTarget -Recurse
```

Claude Code 安装时将 `$toolDirectory` 设置为 `.claude`，其余步骤相同。个人级安装时，将 `$projectRoot` 设置为用户目录。

</details>

<details>
<summary>macOS / Linux 安装命令</summary>

在本仓库根目录执行，将目标路径替换为实际项目。Claude Code 使用 `.claude`。

```bash
skill_source="$(pwd)/skills/java-ddd-team-covenant"
target_project="/absolute/path/to/java-project"
tool_directory=".agents"
skill_parent="$target_project/$tool_directory/skills"
skill_target="$skill_parent/java-ddd-team-covenant"

test -d "$skill_source" || exit 1
test -d "$target_project" || exit 1
test ! -e "$skill_target" || exit 1
mkdir -p "$skill_parent"
cp -R "$skill_source" "$skill_target"
```

个人级安装时将 `target_project` 设置为 `$HOME`。

</details>

安装后在目标项目中调用 skill 并说明任务。以 Codex 为例：

```text
$java-ddd-team-covenant
按规范分析并实现以下需求：
<需求描述>
```

只需规划或审查时，在任务中明确范围。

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

| 主题 | 规范 |
| --- | --- |
| 需求分析与领域建模 | [需求与建模](skills/java-ddd-team-covenant/references/requirements-and-modeling.md) |
| 模块、组件、类命名与对象转换 | [架构与分包](skills/java-ddd-team-covenant/references/architecture-and-packages.md) · [类与转换](skills/java-ddd-team-covenant/references/classes-and-conversions.md) |
| 编码、设计模式与注释 | [编码与模式](skills/java-ddd-team-covenant/references/coding-and-patterns.md) · [Java 注释](skills/java-ddd-team-covenant/references/java-comments.md) |
| 数据访问与存储 | [数据库与 MySQL](skills/java-ddd-team-covenant/references/database.md) · [Redis](skills/java-ddd-team-covenant/references/redis.md) · [Elasticsearch](skills/java-ddd-team-covenant/references/elasticsearch.md) |
| 消息、资源与任务 | [消息](skills/java-ddd-team-covenant/references/messaging.md) · [资源管理](skills/java-ddd-team-covenant/references/resource-management.md) · [调度与协调](skills/java-ddd-team-covenant/references/scheduling-and-coordination.md) |
| 服务治理与工具库 | [服务治理与集成](skills/java-ddd-team-covenant/references/cloud-and-integrations.md) · [工具库](skills/java-ddd-team-covenant/references/libraries.md) |
| 一致性、异常、配置与观测 | [一致性与异常](skills/java-ddd-team-covenant/references/consistency-and-errors.md) · [配置与日志](skills/java-ddd-team-covenant/references/configuration-and-logging.md) |
| 测试与部署 | [验证与交付](skills/java-ddd-team-covenant/references/verification-and-delivery.md) |

## 贡献

通过 [Issues](https://github.com/HJ-Yao/java-dev-covenant-skills/issues) 反馈问题或提出建议，参与修改请阅读[贡献指南](CONTRIBUTING.md)。

## 许可证

本仓库及独立安装目录采用 [MIT License](LICENSE)。

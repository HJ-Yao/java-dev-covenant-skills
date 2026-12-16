# Java Dev Covenant Skills

为 Java 中大型后端项目提供可执行的团队规范。让 Agent 在开发前明确：**需要哪些类、类放哪里、谁负责业务规则、对象在哪个边界转换，以及如何验证改动。**

当前提供 [java-ddd-team-covenant](skills/java-ddd-team-covenant/SKILL.md)，覆盖需求分析、领域建模、技术设计、编码与交付。规则正文采用渐进加载，按任务读取对应 references。

[架构与分层](#架构与分层) · [一次业务调用](#一次业务调用) · [新增类的边界](#新增类的边界) · [快速安装](#快速安装) · [使用方式](#使用方式) · [专题导航](#专题导航) · [贡献](CONTRIBUTING.md)

## 架构与分层

项目采用七个 Maven 模块。入口适配、用例编排、领域规则和技术实现分别承担职责；app 负责启动装配，api 定义外部契约，types 提供公共基础类型。

### 运行时：业务行为与外部能力各有入口

```mermaid
flowchart LR
    entry["HTTP / RPC<br/>MQ / Job"] --> trigger["trigger<br/>协议与身份<br/>校验与映射"]
    trigger --> usecase["case · usecase<br/>事实与领域调用<br/>保存与协作"]
    subgraph domain["domain · 业务规则与内部契约"]
        model["领域模型<br/>维护业务不变量"]
        port["Repository<br/>Port<br/>内部能力契约"]
    end
    usecase -->|"执行业务行为"| model
    usecase -->|"调用所需能力"| port
    port -->|"运行时由注入实现执行"| adapter["infrastructure<br/>仓储与外部适配"]
    adapter --> access["Mapper / SDK<br/>存储与协议处理"]
    access --> resource["数据库 / 缓存<br/>MQ / 外部服务"]
    classDef inbound fill:#e8f5ee,stroke:#3b8061,color:#173d2c
    classDef orchestration fill:#f0eafa,stroke:#8061a6,color:#3f285a
    classDef business fill:#e9f2ff,stroke:#4b78ad,color:#17395f
    classDef technical fill:#fff2df,stroke:#b88642,color:#674516
    classDef outside fill:#f2f4f7,stroke:#8794a5,color:#334155
    class trigger inbound
    class usecase orchestration
    class model,port business
    class adapter,access technical
    class entry,resource outside
```

Case 分别调用领域行为和所需能力；聚合不会因为保存操作而依赖 Mapper。接口调用由基础设施实现完成，结果经过 Case 与 Trigger 按契约返回。api、app、types 的职责见下表，它们不需要串入每一次请求的处理流水线。

| 模块 | 负责什么 | Java 包与关键边界 |
| --- | --- | --- |
| **app** | 启动、运行配置文件、扫描与装配入口 | `<base>.app`；不编写业务流程或业务 Bean |
| **api** | 对外 Java 服务契约、请求响应 DTO、统一响应 | `api.<context>`；公开契约不依赖领域及运行实现 |
| **trigger** | HTTP/RPC/MQ/Job 入口、可信身份、接口基础校验、协议转换 | 按入口协议组织；业务调用进入 case，框架参数留在入口 |
| **case** | 读取事实、调用领域行为、保存及跨能力协作 | Java 包为 `usecase`；不编写 SQL、SDK 协议或领域规则 |
| **domain** | 聚合、实体、VO、领域规则，以及 Repository/Port 契约 | 按领域组织；不依赖 Spring、数据库框架或外部 SDK |
| **infrastructure** | 实现领域契约，隔离存储、中间件与第三方协议 | `adapter`、`dao`、`config`、`component` 各有归属 |
| **types** | 公共错误契约、基础类型和无业务纯工具 | 不承接领域专属模型，不依赖上层或技术框架 |

`case` 是 Maven 模块名；Java 使用 `usecase` 包名，因为 `case` 是 Java 关键字。上下文名称来自领域建模，跨领域流程分组不会自动产生一个新领域。

### 编译依赖

下表是允许使用的本项目依赖；只声明实际直接使用的模块。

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

箭头统一表示“源码可以依赖谁”。虚线是 app 按实际装配选择的依赖；实线是各业务模块允许的依赖方向。图中的允许关系不代表必须把所有模块加入 POM。

| 模块 | 允许依赖 |
| --- | --- |
| types | 无 |
| api | types |
| domain | types |
| case | domain、types |
| infrastructure | domain、types |
| trigger | api、case、domain、types |
| app | 按实际装配需要依赖其他模块 |

**Infrastructure 实现 Domain 定义的接口，因此源码依赖指向 Domain。** 运行时接口调用由注入的基础设施实现完成。Trigger 与 Infrastructure 不相互编译依赖，Domain 不引用基础设施实现。

### 配置与基础设施

- HTTP、RPC、Job 及消息消费入口的 Config，放在对应 `trigger` 协议的 `config` 包，自有 Properties 放其 `config.property`。
- 数据源、Redis、消息生产端及出站客户端的 Config，放在 `infrastructure.config`，自有属性放 `infrastructure.config.property`。
- 业务适配放在 `infrastructure.adapter.<context>.assembler/port/repository`。
- 数据库访问放在 `infrastructure.dao.<context>.mapper/po/param`。MyBatis 接口使用 `IXxxMapper`，不再增加 Dao 转发层。
- 公共技术实现放在 `infrastructure.component.<technology>`，已有 SDK 能完成操作时直接复用，不自动再包一层 Client。

完整位置、创建条件和依赖约束见 [架构与分包](skills/java-ddd-team-covenant/references/architecture-and-packages.md)及[配置规则](skills/java-ddd-team-covenant/references/configuration-and-logging.md)。

## 一次业务调用

以需要保存订单的用例说明职责分工；这不是每个需求都要生成的类清单。

1. `OrderController` 接收协议参数、提取可信身份、完成接口基础校验，并映射内部输入。
2. `SubmitOrderCase` 读取必要事实，调用 `OrderAggregate` 的业务行为，由聚合维护业务不变量。
3. Case 调用 Domain 声明的 `IOrderRepository`；注入的 `OrderRepository` 实现负责转换、事务和持久化。
4. `IOrderMapper` 执行 SQL，`OrderPO` 表示单表记录；结果经过所属边界映射为对外响应。

查询可以返回明确的只读结果，无需为了分层加载完整聚合。没有持久化需求时，不创建 Repository。只有模型无法承担的独立领域规则，才引入领域服务。

## 新增类的边界

| 遇到的情况 | 规则如何决定 |
| --- | --- |
| 已有类能够承担同一职责 | 修改或复用，不新增同义类型 |
| 外部 DTO 与内部输入字段相同 | 仍隔离外部契约，按条件在入口直接构造或提取映射器 |
| 业务 Command/Query 需要访问数据库 | 仓储映射为标量、PO 或数据库 Param，不直接交给 Mapper |
| 联表返回只读业务结果 | 按结果语义复用或定义只读 VO，不机械增加 Row/DTO 中转副本 |
| 为一个步骤增加 Service、Factory、Node | 先核对独立职责及模式成立条件，不按调用层级生成包装 |
| 接入 Redis、MQ 或其他组件 | 先查自动配置、已有客户端和适配器，缺少实际职责就不新增类 |
| 准备模型后调用 Port、再接受结果 | Case 直接编排；没有独立领域规则不增加 DomainService |
| 一个模型有多种互斥字段组合 | 在该模型内使用具名静态创建方法，不自动新增 Factory 或子类 |

类名、对象所有权、转换门槛见 [类与转换](skills/java-ddd-team-covenant/references/classes-and-conversions.md)。单表 PO 按真实或逻辑表名推导：`user_` 对应 `UserPO`，`user_account_` 对应 `UserAccountPO`；不擅自删除业务前缀。

分层之外还要验证真实行为：批量操作被拒绝时不能留下部分变更；调用已发出却结果未知时先回查，不能仅凭异常名重试；日志脱敏后仍需保留安全诊断信息。对应判定见[内部逻辑](skills/java-ddd-team-covenant/references/coding-and-patterns.md#code-002基本编码和校验)、[失败阶段](skills/java-ddd-team-covenant/references/consistency-and-errors.md#失败发生阶段)和[日志责任](skills/java-ddd-team-covenant/references/configuration-and-logging.md#log-001日志责任)。

## 快速安装

复制完整的 `skills/java-ddd-team-covenant` 目录，保留 `SKILL.md`、`references` 和 `LICENSE`。推荐先使用项目级安装，让团队能核对同一份规则。

| 工具 | 项目级位置 | 个人级位置 | 显式调用 |
| --- | --- | --- | --- |
| Codex | `<项目>/.agents/skills/java-ddd-team-covenant` | `~/.agents/skills/java-ddd-team-covenant` | `$java-ddd-team-covenant` |
| Claude Code | `<项目>/.claude/skills/java-ddd-team-covenant` | `~/.claude/skills/java-ddd-team-covenant` | `/java-ddd-team-covenant` |

安装位置与调用方式见 [Codex 官方文档](https://learn.chatgpt.com/docs/build-skills)及 [Claude Code 官方文档](https://code.claude.com/docs/en/skills)，核对日期：2026-12-15。同名副本先核对来源和版本，升级时替换原安装位置。

```shell
git clone --branch main https://github.com/HJ-Yao/java-dev-covenant-skills.git
cd java-dev-covenant-skills
```

<details>
<summary>Windows / PowerShell 安装命令</summary>

在本仓库根目录打开 PowerShell。将目标路径替换成实际存在的 Java 项目，选择一个工具的目录。

```powershell
$skillSource = (Resolve-Path -LiteralPath './skills/java-ddd-team-covenant').Path
$projectRoot = (Resolve-Path -LiteralPath 'F:\Back-End\Project\YourJavaProject').Path

# Codex 使用 .agents，Claude Code 使用 .claude。
$toolDirectory = '.agents'
$skillParent = Join-Path $projectRoot "$toolDirectory/skills"
$skillTarget = Join-Path $skillParent 'java-ddd-team-covenant'

if (Test-Path -LiteralPath $skillTarget) {
    throw '目标已存在，请按升级步骤处理。'
}
New-Item -ItemType Directory -Path $skillParent -Force | Out-Null
Copy-Item -LiteralPath $skillSource -Destination $skillTarget -Recurse
Get-Content -LiteralPath (Join-Path $skillTarget 'SKILL.md') -Encoding utf8 -TotalCount 8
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

## 使用方式

安装后进入目标项目，显式调用 skill 并说明具体任务。例如在 Codex 中：

```text
$java-ddd-team-covenant
审查当前需求的实现方案，先给出领域边界、调用路径和新增/修改/复用清单。
本轮先规划，暂不修改代码。
```

实现任务会按需读取相关规则：需求分析与建模，技术设计及类清单，编码，行为与架构验证，交付。缺少会改变业务结果的条件时，Agent 应说明已分析内容和具体缺项，再向使用者确认。

确认 Agent 实际读取了目标安装目录和 references。修改已有项目时，普通需求限定影响范围；明确授权的重构按照确认范围执行。代码审查应检查真实调用链及失败路径，命名和目录符合要求只是其中一部分。

## 专题导航

| 要解决的问题 | 阅读位置 |
| --- | --- |
| 需求分析、事件风暴、四色建模与聚合边界 | [需求与建模](skills/java-ddd-team-covenant/references/requirements-and-modeling.md) |
| 模块、分包、接口命名和对象转换 | [架构](skills/java-ddd-team-covenant/references/architecture-and-packages.md)、[类与转换](skills/java-ddd-team-covenant/references/classes-and-conversions.md) |
| 内部逻辑、设计模式和 JavaDoc | [编码与模式](skills/java-ddd-team-covenant/references/coding-and-patterns.md)、[Java 注释](skills/java-ddd-team-covenant/references/java-comments.md) |
| 参数隔离、联表读取、MySQL 字段与并发写入 | [数据访问](skills/java-ddd-team-covenant/references/database.md) |
| 事务、幂等、Outbox、错误码和异常出口 | [一致性与异常](skills/java-ddd-team-covenant/references/consistency-and-errors.md) |
| MQ、Redis、ES、调度、服务治理与工具库 | 从 [SKILL.md 专题路由](skills/java-ddd-team-covenant/SKILL.md#专题读取)按所用组件读取 |
| 中间件资源名称、KeyBuilder 与中心字典 | [资源管理](skills/java-ddd-team-covenant/references/resource-management.md) |
| Config/Properties、YML/XML、日志与追踪 | [配置与日志](skills/java-ddd-team-covenant/references/configuration-and-logging.md) |
| 测试目录、构建验证、部署与制品交付 | [验证与交付](skills/java-ddd-team-covenant/references/verification-and-delivery.md) |

## 版本、升级与验证

规则仍在迭代。`main` 提供最新源码；需要固定版本时，记录提交 SHA 或使用仓库实际存在的标签，已发布版本以 [Releases](https://github.com/HJ-Yao/java-dev-covenant-skills/releases) 为准。

升级时记录原版本，将旧副本移出工具扫描目录备份，再复制新版完整目录，避免残留参考文件。仓库更新不会自动更新已经复制到项目或个人技能目录的副本；更新后确认当前工具读取了新内容，必要时重启会话。

本仓库的维护者评估材料放在忽略的 `local` 中，不随 Clone 分发，不作为贡献者必须运行的检查。规范结构校验、样例编译、目标项目测试和真实环境演练分别报告；实际交付以本次执行的命令与结果为准。

## 贡献与许可证

问题反馈、规则讨论、分支和 PR 流程见 [贡献说明](CONTRIBUTING.md)。引用外部资料时区分来源要求与团队选择。

本仓库及独立安装目录采用 [MIT License](LICENSE)。规范采用 [Agent Skills 格式](https://agentskills.io/specification)；架构表达参考 [COLA](https://github.com/alibaba/COLA) 对模块职责与关系的说明方式。

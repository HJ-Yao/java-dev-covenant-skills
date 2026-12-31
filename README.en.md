# Java Dev Covenant Skills

[简体中文](README.md) | **English**

Six [Agent Skills](https://agentskills.io/specification) for Java backend teams. Start a business feature with `java-ddd-team-covenant` to define the domain model and scope the changes. The agent then reads the relevant specialist rules. For a focused task such as reviewing SQL, diagnosing message acknowledgements or configuring monitoring, use the corresponding skill directly.

[Available Skills](#available-skills) · [Quick Start](#quick-start) · [Architecture](#architecture) · [Documentation](#documentation) · [Contributing](#contributing)

## Available Skills

| Skill | When to use it | May also need |
| --- | --- | --- |
| [`java-ddd-team-covenant`](skills/java-ddd-team-covenant/SKILL.md) | Business requirements, domain modeling, seven-module architecture, class design, conversions, transactions and resource ownership | All five specialties |
| [`java-coding-conventions`](skills/java-coding-conventions/SKILL.md) | Java conventions, Javadoc, errors, configuration, libraries and testing | None |
| [`java-data-access`](skills/java-data-access/SKILL.md) | Persistence, SQL, MyBatis, data sources, caches, search and document stores | Coding |
| [`java-messaging`](skills/java-messaging/SKILL.md) | Message contracts, delivery, acknowledgements, ordering, retries, dead letters and replay | Coding, Data |
| [`java-service-integration`](skills/java-service-integration/SKILL.md) | External services, RPC, traffic management, distributed transaction systems, scheduling and coordination | Coding, Data, Messaging |
| [`java-operations`](skills/java-operations/SKILL.md) | Logging, metrics, tracing, deployment, artifact publishing and rollback | Coding |

The last column shows which skills may be needed if the work expands. Each `SKILL.md` lists the conditions for loading its own `references/` and any additional skills. A standalone specialist follows the target project's existing architecture.

## Quick Start

For team use, install all six directories together. For a focused task, copy just the relevant directory with its `SKILL.md`, `references/`, `scripts/` and `LICENSE` intact.

The bundled scripts use Python 3.9+ and its standard library. Each skill can read selected rule sections offline. The DDD and coding skills also check module boundaries, Java declarations and test reports. No extra CLI or build plugin is required. The checks index source text and do not resolve Java types or the full effective Maven model. Verify those contracts with the project build. If scripts cannot run, the agent reads the same sections and reports unverified checks.

| Tool | Project directory | Personal directory | Invocation example |
| --- | --- | --- | --- |
| [Codex](https://learn.chatgpt.com/docs/build-skills) | `<project>/.agents/skills/` | `~/.agents/skills/` | `$java-ddd-team-covenant` |
| [Claude Code](https://code.claude.com/docs/en/skills) | `<project>/.claude/skills/` | `~/.claude/skills/` | `/java-data-access` |

```shell
git clone --branch main https://github.com/HJ-Yao/java-dev-covenant-skills.git
cd java-dev-covenant-skills
```

Run the commands below from the repository root. Replace the project path with an existing directory. For Claude Code, change `.agents` to `.claude`. For a personal installation, use your home directory as the project root.

<details>
<summary>Windows / PowerShell</summary>

To install data access alone, replace the `$skills` assignment with `$skills = @(Get-Item -LiteralPath './skills/java-data-access' -ErrorAction Stop)`.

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

To install data access alone, replace `skills=(skills/java-*)` with `skills=(skills/java-data-access)`.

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

**Upgrading from the previous version** requires backing up existing directories outside the tool's search paths, copying the new directories from the same revision and reloading the skills. Users of the former standalone DDD package need all six for the same coverage. The commands stop if a selected directory already exists.

### Example

```text
$java-ddd-team-covenant Design and implement order creation. Save orders in MySQL and reliably notify downstream services via Kafka.
```

DDD establishes aggregate and transaction boundaries. Coding, Data and Messaging cover the Java implementation, persistence and delivery. Modeling the aggregate and business rules alone needs only DDD. For an SQL index review, invoke `$java-data-access` directly.

A project-wide refactor starts with a review of the existing modules and capabilities. Name a module or call path to narrow the scope. Each skill selects rules by the affected objects, operations and impact. The agent reads the relevant sections in full for each batch, checks the actual changes against the initial scope and reports evidence and outstanding issues.

Each entry point tells the agent when to locate and read other installed skills. If a required skill is missing, the agent lists what is missing, why it is needed and which steps are blocked, then continues independent work. Install and reload the missing skills or explicitly authorize using existing project conventions.

### Rule selection and verification

The entry skill builds one temporary plan from confirmed facts and applies the prerequisites declared beside each section. Inventory hints require confirmation. Each phase returns only unread sections. If the source or scope changes, the agent reassesses the plan and records fresh evidence before reporting.

The report distinguishes passed, failed, pending, unverified and inapplicable checks. Acknowledging a page records receipt only. Automated checks cover structure and test discovery. The agent still checks business behavior and inherited contracts. No additional service, build plugin or global command is required.

## Architecture

`java-ddd-team-covenant` defines seven Maven modules for the target Java project:

| Module | Responsibility |
| --- | --- |
| `app` | Application startup, runtime configuration, and resource loading |
| `api` | Public service interfaces, request and response DTOs, and a unified response contract |
| `trigger` | HTTP, RPC, message, and job entry points; protocol adaptation, trusted identity, and basic validation |
| `case` | Use-case orchestration: loading facts, invoking domain behavior, saving changes, and coordinating capabilities; the Java package is named `usecase` |
| `domain` | Domain models, business rules, and Repository/Port interfaces |
| `infrastructure` | Implementations of domain contracts and adapters for storage, middleware, and external services |
| `types` | Shared foundation types, error contracts, and pure utilities without business dependencies |

### Runtime Interactions

```mermaid
flowchart LR
    entry["HTTP / RPC<br/>MQ / Job"] --> trigger["trigger<br/>Protocol and identity<br/>Validation and mapping"]
    trigger --> usecase["case · usecase<br/>Load facts and invoke domain<br/>Save and coordinate"]
    usecase -->|"Invoke domain behavior and contracts"| domain["domain<br/>Domain models<br/>Business rules<br/>Repository interfaces<br/>Port interfaces"]
    domain -->|"Injected implementations handle interface calls"| adapter["infrastructure<br/>Repository implementations<br/>External capability adapters"]
    adapter --> databaseAccess["Mapper / Driver<br/>Template"]
    databaseAccess --> database["Relational databases<br/>MongoDB, etc."]
    adapter --> searchAccess["Search / vector<br/>clients"]
    searchAccess --> search["ES / OpenSearch<br/>Vector stores, etc."]
    adapter --> cacheAccess["Cache clients"]
    cacheAccess --> cache["Redis<br/>Local caches, etc."]
    adapter --> producer["Producer<br/>Messaging clients"]
    producer --> broker["Kafka / RabbitMQ<br/>RocketMQ, etc."]
    adapter --> remoteClient["HTTP / RPC<br/>Client / SDK"]
    remoteClient --> remoteService["External services"]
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

Repository/Port interfaces belong to Domain; their implementations belong to Infrastructure. At runtime, injected implementations handle the interface calls shown above. The source dependency is Infrastructure → Domain. Database, search, cache, messaging, and external service access are added as needed.

<details>
<summary>Module dependencies and infrastructure packages</summary>

```mermaid
flowchart TB
    app["app<br/>Startup and wiring"]
    trigger["trigger<br/>Inbound adaptation"]
    api["api<br/>Public contracts"]
    usecase["case · usecase<br/>Use-case orchestration"]
    infrastructure["infrastructure<br/>Technical implementations"]
    domain["domain<br/>Business rules and contracts"]
    types["types<br/>Shared foundation types"]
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

Arrows show allowed source dependency directions. Dashed arrows are dependencies that `app` selects as needed for wiring. Declare only the direct dependencies the project actually uses.

| Infrastructure package | Responsibility |
| --- | --- |
| `adapter.<context>` | Implement domain contracts and map business objects to storage or external protocols |
| `dao.<context>` | SQL Mappers, single-table POs, and database parameters |
| `component.<technology>` | Custom technical capabilities that are actually needed, grouped by capability with a flat package structure by default |
| `config`, `config.property` | Infrastructure wiring and binding of application-defined configuration properties |

Inbound wiring belongs to the corresponding protocol package in `trigger`; infrastructure and outbound wiring belong to `infrastructure`. See [Architecture and Packages](skills/java-ddd-team-covenant/references/architecture-and-packages.md) for the full rules.

</details>

## Documentation

The skill instructions and detailed references are currently written in Chinese.

| Skill | Rule references |
| --- | --- |
| DDD | [Modeling](skills/java-ddd-team-covenant/references/requirements-and-modeling.md) · [Behavioral invariants](skills/java-ddd-team-covenant/references/business-invariants.md) · [Architecture](skills/java-ddd-team-covenant/references/architecture-and-packages.md) · [Types and conversions](skills/java-ddd-team-covenant/references/classes-and-conversions.md) · [Domain logic and patterns](skills/java-ddd-team-covenant/references/domain-and-patterns.md) · [Consistency](skills/java-ddd-team-covenant/references/consistency.md) · [Resource dictionary](skills/java-ddd-team-covenant/references/resource-management.md) |
| Coding | [Coding standards](skills/java-coding-conventions/references/coding-standards.md) · [Javadoc](skills/java-coding-conventions/references/java-comments.md) · [Errors](skills/java-coding-conventions/references/exception-handling.md) · [Configuration](skills/java-coding-conventions/references/configuration.md) · [Libraries](skills/java-coding-conventions/references/libraries.md) · [Testing](skills/java-coding-conventions/references/testing.md) |
| Data | [Persistence](skills/java-data-access/references/persistence.md) · [MySQL](skills/java-data-access/references/mysql.md) · [Data sources](skills/java-data-access/references/datasource.md) · [Redis](skills/java-data-access/references/redis.md) · [Local cache](skills/java-data-access/references/local-cache.md) · [Elasticsearch](skills/java-data-access/references/elasticsearch.md) · [MongoDB](skills/java-data-access/references/mongodb.md) |
| Messaging | [Messaging contracts](skills/java-messaging/references/messaging.md) · [Kafka](skills/java-messaging/references/kafka.md) · [RabbitMQ](skills/java-messaging/references/rabbitmq.md) · [RocketMQ](skills/java-messaging/references/rocketmq.md) · [Redis Streams](skills/java-messaging/references/redis-streams.md) |
| Integration | [External services](skills/java-service-integration/references/external-services.md) · [Spring Cloud](skills/java-service-integration/references/spring-cloud.md) · [Traffic management](skills/java-service-integration/references/service-governance.md) · [Distributed transactions](skills/java-service-integration/references/distributed-transaction.md) · [Scheduling](skills/java-service-integration/references/scheduling.md) · [Coordination](skills/java-service-integration/references/coordination.md) |
| Operations | [Logging](skills/java-operations/references/logging.md) · [Observability](skills/java-operations/references/observability.md) · [Deployment](skills/java-operations/references/deployment.md) · [Releases](skills/java-operations/references/release.md) |

## Contributing

Use [Issues](https://github.com/HJ-Yao/java-dev-covenant-skills/issues) to report problems or suggest improvements. To submit changes, read the [Contributing Guide](CONTRIBUTING.en.md).

## License

This repository and the independently installable skill directory are licensed under the [MIT License](LICENSE).

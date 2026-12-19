# Java Dev Covenant Skills

[简体中文](README.md) | **English**

A collection of team conventions for Java backend development. These skills help agents follow consistent rules during requirements analysis, domain modeling, design, implementation, and review, with explicit responsibilities, names, package locations, object conversions, and verification criteria.

Each skill follows the [Agent Skills format](https://agentskills.io/specification), with `SKILL.md` as its entry point and detailed rules in `references`, loaded as needed for the task.

[Available Skills](#available-skills) · [Quick Start](#quick-start) · [Architecture](#architecture) · [Documentation](#documentation) · [Contributing](#contributing)

## Available Skills

| Skill | Scope |
| --- | --- |
| [Java DDD Team Covenant](skills/java-ddd-team-covenant/SKILL.md) | Requirements analysis, DDD modeling, development, refactoring, and code review for Java, Maven, and Spring projects |

## Quick Start

Copy the complete `skills/java-ddd-team-covenant` directory, including `SKILL.md`, `references`, and `LICENSE`. For team use, install it in the project directory.

| Tool | Project location | Personal location | Explicit invocation |
| --- | --- | --- | --- |
| Codex | `<project>/.agents/skills/java-ddd-team-covenant` | `~/.agents/skills/java-ddd-team-covenant` | `$java-ddd-team-covenant` |
| Claude Code | `<project>/.claude/skills/java-ddd-team-covenant` | `~/.claude/skills/java-ddd-team-covenant` | `/java-ddd-team-covenant` |

See the [Codex documentation](https://learn.chatgpt.com/docs/build-skills) and [Claude Code documentation](https://code.claude.com/docs/en/skills) for installation locations and invocation. To update, back up the old installation outside the installation directory, then copy the complete new directory and reload the skill.

```shell
git clone --branch main https://github.com/HJ-Yao/java-dev-covenant-skills.git
cd java-dev-covenant-skills
```

<details>
<summary>Windows / PowerShell installation</summary>

Open PowerShell at the repository root. Replace the target path with an existing Java project and choose the directory for your tool.

```powershell
$skillSource = (Resolve-Path -LiteralPath './skills/java-ddd-team-covenant').Path
$projectRoot = (Resolve-Path -LiteralPath 'C:\path\to\your-java-project').Path

# Use .agents for Codex or .claude for Claude Code.
$toolDirectory = '.agents'
$skillParent = Join-Path $projectRoot "$toolDirectory/skills"
$skillTarget = Join-Path $skillParent 'java-ddd-team-covenant'

if (Test-Path -LiteralPath $skillTarget) {
    throw 'The target already exists. Back it up and move it outside the installation directory before installing.'
}
New-Item -ItemType Directory -Path $skillParent -Force | Out-Null
Copy-Item -LiteralPath $skillSource -Destination $skillTarget -Recurse
```

For Claude Code, set `$toolDirectory` to `.claude`. For a personal installation, set `$projectRoot` to your user directory.

</details>

<details>
<summary>macOS / Linux installation</summary>

Run these commands at the repository root and replace the target path with your project. Use `.claude` for Claude Code.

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

For a personal installation, set `target_project` to `$HOME`.

</details>

After installation, invoke the skill in your target project and describe the task. For example, in Codex:

```text
$java-ddd-team-covenant
Analyze and implement the following requirement according to the conventions:
<requirement description>
```

For planning or review only, state that scope explicitly in your request.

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

| Topic | References |
| --- | --- |
| Requirements analysis and domain modeling | [Requirements and Modeling](skills/java-ddd-team-covenant/references/requirements-and-modeling.md) |
| Modules, components, class naming, and object conversions | [Architecture and Packages](skills/java-ddd-team-covenant/references/architecture-and-packages.md) · [Classes and Conversions](skills/java-ddd-team-covenant/references/classes-and-conversions.md) |
| Coding, design patterns, and comments | [Coding and Patterns](skills/java-ddd-team-covenant/references/coding-and-patterns.md) · [Java Comments](skills/java-ddd-team-covenant/references/java-comments.md) |
| Data access and storage | [Database and MySQL](skills/java-ddd-team-covenant/references/database.md) · [Redis](skills/java-ddd-team-covenant/references/redis.md) · [Elasticsearch](skills/java-ddd-team-covenant/references/elasticsearch.md) |
| Messaging, resources, and jobs | [Messaging](skills/java-ddd-team-covenant/references/messaging.md) · [Resource Management](skills/java-ddd-team-covenant/references/resource-management.md) · [Scheduling and Coordination](skills/java-ddd-team-covenant/references/scheduling-and-coordination.md) |
| Service governance and libraries | [Service Governance and Integrations](skills/java-ddd-team-covenant/references/cloud-and-integrations.md) · [Libraries](skills/java-ddd-team-covenant/references/libraries.md) |
| Consistency, errors, configuration, and observability | [Consistency and Errors](skills/java-ddd-team-covenant/references/consistency-and-errors.md) · [Configuration and Logging](skills/java-ddd-team-covenant/references/configuration-and-logging.md) |
| Testing and deployment | [Verification and Delivery](skills/java-ddd-team-covenant/references/verification-and-delivery.md) |

## Contributing

Use [Issues](https://github.com/HJ-Yao/java-dev-covenant-skills/issues) to report problems or suggest improvements. To submit changes, read the [Contributing Guide](CONTRIBUTING.en.md).

## License

This repository and the independently installable skill directory are licensed under the [MIT License](LICENSE).

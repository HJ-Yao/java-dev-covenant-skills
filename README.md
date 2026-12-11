# Java Dev Covenant Skills

面向 Java 开发的团队约定 skill 集合，覆盖需求分析、DDD 建模、技术设计、编码、验证与部署。

当前内容按首个 Beta 版本 `v0.1.0-beta.1` 准备，规则仍在迭代。已发布版本以仓库标签和 GitHub Release 为准，更新前核对规则变化和已有项目决策。

## 已有 skill

| Skill | 用途 |
| --- | --- |
| [java-ddd-team-covenant](skills/java-ddd-team-covenant/SKILL.md) | Java DDD 七模块团队规范，包含建模、分包依赖、类与转换、模式、中间件、资源字典、配置日志和交付规则 |

## 安装范围

安装对象为完整的 `skills/java-ddd-team-covenant` 目录，包含 SKILL.md、references 和 LICENSE。首次使用推荐项目级安装，确保本项目规则随仓库管理。

| 工具 | 项目级位置 | 个人级位置 | 显式调用 |
| --- | --- | --- | --- |
| Codex | `<项目>/.agents/skills/java-ddd-team-covenant` | `~/.agents/skills/java-ddd-team-covenant` | `$java-ddd-team-covenant` |
| Claude Code | `<项目>/.claude/skills/java-ddd-team-covenant` | `~/.claude/skills/java-ddd-team-covenant` | `/java-ddd-team-covenant` |

选择需要的工具安装。同一工具内的同名副本先核对来源和版本，升级时替换原安装位置。

安装位置与调用方式依据官方文档，文档核对日期为 2026-12-10。[Codex 文档](https://learn.chatgpt.com/docs/build-skills)、[Claude Code 文档](https://code.claude.com/docs/en/skills)

## 取得内容

通过 `main` 分支取得当前内容。该分支会随提交更新；需要固定版本时，使用仓库中实际存在的版本标签。

```shell
git clone --branch main https://github.com/HJ-Yao/java-dev-covenant-skills.git
cd java-dev-covenant-skills
```

## Windows 安装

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

## macOS / Linux 安装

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

## 验证调用

安装后进入目标项目开启新会话。Codex 可通过 `/skills` 查找，再发送下列请求。

```text
$java-ddd-team-covenant
只读规划。Redis starter 已支持连接地址和读取超时，本次只修改两个值。
需要新增哪些 Java 类？请同时说明 Controller 业务字段封装门槛、
框架参数是否计数、HTTP 入口与基础设施配置类各自的位置，并引用规则编号。
```

Claude Code 使用相同请求，将第一行改为 `/java-ddd-team-covenant`。

检查实际加载的是目标项目中的安装路径，能够读取 references，且回答体现无需新增配置/客户端类、框架参数不计入业务字段门槛、HTTP 入口配置归 trigger.http.config、基础设施配置归 infrastructure.config。只识别名称但读不到参考文件时，检查工具的本地读取权限。

## 升级与回退

1. 取得目标标签版本，阅读对应规则变化。
2. 结束使用旧副本的会话，将原 skill 完整目录移动到工具扫描目录之外备份，记录原版本。
3. 将新版完整目录复制到原位置，保留随包 LICENSE。整目录替换，避免残留已经删除的参考文件。
4. 开新会话重做验证调用。失败时，将新版目录移出扫描范围，把备份恢复到原位置。
5. 已有业务项目先检查差异和受影响调用链，普通需求沿用已确认的项目决策。

## 使用约定

先读取 SKILL.md，再按任务读取对应 references。修改 Kafka 消费失败处理时读取 MSG-004、MSG-005 和 KAFKA-003。

- 条件成立时执行强制规则，类、目录和中间件按实际职责创建。
- 业务条件缺失时列出缺项。
- 讨论和审核任务输出方案或问题，实现、部署与推送遵循当前授权。
- 中间件资源登记复用团队平台，没有平台时使用项目内资源字典。
- 业务适配按 `infrastructure.adapter.<context>.assembler/port/repository` 组织，数据访问按 `infrastructure.dao.<context>.mapper/po/param` 组织。
- MyBatis 接口使用 `IXxxMapper`；单表 PO 按真实或逻辑表名转换为大驼峰后追加 PO，例如 `user_` 对应 `UserPO`。
- 技术资源名称与生成器归所属 component；入口配置归 trigger 对应协议，基础设施配置归 infrastructure.config，属性在各自 config.property。

## 参与贡献

问题反馈、规则讨论、分支和 PR 流程见 [贡献说明](CONTRIBUTING.md)。

## 许可证

本仓库采用 [MIT License](LICENSE)。独立安装目录包含相同的 LICENSE，复制和分发时一并保留。

## 格式参考

- [Agent Skills 格式规范](https://agentskills.io/specification)
- [Skill 编写最佳实践](https://platform.claude.com/docs/en/agents-and-tools/agent-skills/best-practices)

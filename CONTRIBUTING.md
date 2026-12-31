# 贡献指南

**简体中文** | [English](CONTRIBUTING.en.md)

欢迎通过反馈问题、改进文档、修正规则或新增 skill 参与 Java Dev Covenant Skills。

开始前请阅读 [README](README.md)，了解已有 skill 及其适用范围。各 skill 的入口是 `SKILL.md`，详细规范位于对应的 `references` 目录。

## 反馈问题与提出建议

提交前先搜索已有的 [Issues](https://github.com/HJ-Yao/java-dev-covenant-skills/issues) 和 [Pull Requests](https://github.com/HJ-Yao/java-dev-covenant-skills/pulls)，避免重复讨论。

- **反馈缺陷**：使用“缺陷反馈”模板，提供 skill 的提交 SHA 或标签、相关工具与环境、最小复现步骤、实际结果和期望结果；能够定位时附上规则编号。
- **调整规则或新增 skill**：使用“规则变更”模板，说明问题场景、建议方案、适用条件、兼容影响与验证方式。涉及分层、命名或依赖方向的变更，请先讨论方案。
- **修正错别字、链接或排版**：可以直接提交 PR，无需先创建 Issue。

复现材料请使用脱敏后的最小片段，移除凭据、个人信息及未获授权的代码和数据。

## 提交修改

### 1. 准备分支

无仓库写权限的贡献者，请先在 GitHub 上 Fork 本仓库，再克隆自己的 Fork。以下命令中的 `YOUR_USERNAME` 替换为你的 GitHub 用户名：

```shell
git clone https://github.com/YOUR_USERNAME/java-dev-covenant-skills.git
cd java-dev-covenant-skills
git remote add upstream https://github.com/HJ-Yao/java-dev-covenant-skills.git
git fetch upstream
git switch -c docs/clarify-rule upstream/main
```

`origin` 指向你的 Fork，`upstream` 指向本仓库。已有克隆时先用 `git remote -v` 确认地址，不重复添加 remote。

有写权限的贡献者可以直接从本仓库最新主分支创建主题分支：

```shell
git fetch origin
git switch -c docs/clarify-rule origin/main
```

分支按变更类型使用 `docs/`、`fix/`、`feat/` 或 `refactor/` 前缀。一次 PR 聚焦一个问题，避免混入无关重构或格式调整。

### 2. 修改并验证

- 沿用已有文档结构和规则编号；调整规则时同步修改相关章节、入口路由、名称、链接及相反条件。
- 明确规则的触发条件、预期行为和验证方式。示例用于解释规则，不把特定项目的业务模型设为通用要求。
- 引用外部资料时提供来源，并区分来源要求与本仓库的团队约定。
- 新增 skill 时，提供完整的 `SKILL.md`、所需参考文件和许可证，并在 README 中增加入口。
- Markdown 使用 UTF-8、LF 换行和末尾换行；检查相对链接、标题锚点、表格、代码块及架构图的渲染。

公共脚本与路由只改根目录的 `scripts/rules.py` 和 `scripts/routes.properties`，用 Python 3.9+ 在仓库根目录运行 `python scripts/sync_scripts.py --sync`，将各 Skill 副本一并纳入 PR。调整检查项时同步正文和脚本参数，验证通过、违规和待确认场景。

元数据跟随 Markdown 正文。`id` 稳定且唯一，`phase` 指定阶段，`on` 用逗号表示任一、`+` 表示同时、`*` 表示该专项必选。`needs` 只引用本专项同阶段或更早的前置规则，`check` 指定自动检查证据，所有规则都要语义复核。用各目录的 `rules.py --check` 校验依赖，结合 `plan`、`read`、`record`、`report` 验证命中、不命中和证据过期。

提交前运行：

```shell
git diff --check
python scripts/sync_scripts.py --check
```

纯文字或排版修改检查内容、链接和渲染即可。会改变 Agent 决策或生成结果的规则修改，还应使用最小任务验证修改前后的行为，在 PR 中提供任务、结果及使用版本；涉及生成代码时记录实际执行的编译或测试。无法完成的验证需说明原因。

### 3. 提交并推送

使用 `git add` 添加本次修改的文件，通过 `git diff --cached` 确认提交范围，再提交并推送主题分支：

```shell
git commit -m "docs: 澄清规则适用范围"
git push -u origin docs/clarify-rule
```

提交标题使用 `类型: 变更说明`，说明具体修改，例如 `fix: 统一配置类的归属规则`。不要提交凭据、IDE 配置、构建产物或临时文件。

### 4. 创建 Pull Request

向本仓库的 `main` 分支提交 PR，按照 [PR 模板](.github/PULL_REQUEST_TEMPLATE.md) 填写变更说明、验证结果和兼容影响。

- 尚需讨论或验证时创建 Draft PR，准备完成后标记为 Ready for review。
- 有相关 Issue 时附上链接；完整解决该问题时可使用 `Closes #编号`。
- 根据审核意见修改后继续推送同一分支，PR 会自动更新。
- 审核期间如主分支发生相关变更，同步后重新检查受影响内容。

维护者审核通过后合并，默认使用 Squash merge。合并后可以删除主题分支。

## 许可证

提交的内容应当是你有权贡献的内容，并可按本仓库的 [MIT License](LICENSE) 分发。引用第三方内容时保留必要的来源及许可说明。

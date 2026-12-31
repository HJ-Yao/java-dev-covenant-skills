---
name: java-coding-conventions
license: MIT
description: >-
  用于编写、重构或审查 Java 代码、Javadoc 和测试，规范命名、参数排版、枚举、异常与错误码、
  Spring 装配、YML/XML 和工具库。可独立用于既有项目，不要求迁移工程架构。
---

# Java 团队编码规范

先核对已有代码、JDK、框架和已确定的模块边界。契约依据不明且影响对外行为时，说明阻塞点并询问，继续不依赖它的工作。本专项独立执行，不依赖其他 Skill。

## 执行顺序

根入口负责一次规划。读完所有命中的 `SKILL.md`，专项共用根会话，不另起计划。按**对象、操作、影响**选择事实，含新增、修改、删除、复用和存量审查。只阅读背景不触发改造。仅审查时不修改项目。

1. 从项目根用 Python 3.9+ 运行 `python "<入口目录>/scripts/rules.py" plan --facts "逗号分隔的事实"`。只激活已确认事实对应的专项，不确定的事实用 `--list` 核对。先比对用户要求、项目决策、模块、调用链和返回的候选。候选仅作线索，依赖存在不等于使用。后续操作沿用根入口脚本，加 `--session "<SESSION 路径>"`，串行执行。`plan --facts ...` 增量补充确认的事实，`--details` 看来源。
2. 用 `read` 依次取分析、模型、设计、编码、验证、部署中的命中项。按宿主可显示的字符数用 `--limit` 控制每页预算，默认 4800，单条正文不拆。当前页正文完整进入上下文后，下一次 `read --ack 回执` 确认并取下页。`NEXT record` 后用 `read --ack 回执` 确认末页。回执表示已读，不表示通过。截断时不确认，重读本页。只在当前阶段齐全后实施该批。压缩后用 `read --again ID` 恢复。检索、摘要、转存不能替代正文。
3. 源码先查签名和调用方，再读相关方法、契约和上下文。复用未变化的内容与证据，长日志只取汇总和异常。范围变化或交付前执行 `plan --session "<路径>"`，核对真实差异、未跟踪和删除文件、受影响的调用方。补事实和漏读项，快照或计划变化会清空验收状态，保留已确认且内容相同的正文。复用有依据的未受影响证据，重验受影响项，最后集中记录。

## 本地规则

手写声明、方法体和测试源码用 `java`，按实际补 `test-source,interface,abstract,override,enum,constant,method,change,doc,commented,todo`。测试审查、迁移、插件范围分别用 `tests,test-move,pom-tests`。纯文档或格式改动不强制新增测试。
- 异常和错误码 `exception,error-code`，恢复、关闭 `catch,close`，协议错误 `protocol`，补实际入口 `http,security,rpc,consumer,job`。HTTP 校验加 `validation`。
- 装配、配置类型、自有属性、动态刷新用 `assembly,config-type,properties,refresh`。配置文件按格式用 `yml,xml,pom`。依赖引入、复核、替换或删除用 `library`，按能力加 `utility,json,lombok,time,money`。

[coding-standards](references/coding-standards.md) · [configuration](references/configuration.md) · [exception-handling](references/exception-handling.md) · [java-comments](references/java-comments.md) · [libraries](references/libraries.md) · [testing](references/testing.md)

## 自动检查

使用本 Skill 的 Java 命令，将脚本名及参数换为下表内容，项目根目录用绝对路径。全量重构在改动前建立基线，改后复查。局部任务只处理授权范围，纯设计不执行源码检查。

| 对象 | 脚本及参数 | 复核 |
| --- | --- | --- |
| 编写或审查手写 Java，含测试源码 | `python <Skill目录>/scripts/check_java.py <项目根或源码文件>` | 声明、排版、Javadoc 和配置类型命名。人工核对继承契约、注释与行为的一致性 |
| 测试归属、被测类移动或测试范围 | `python <Skill目录>/scripts/check_tests.py <项目根>` | 实际被测对象、同包、命名和漏测 |
| Maven 测试执行后 | `python <Skill目录>/scripts/check_tests.py <项目根> --reports` | 结合本次构建日志核对 Surefire 和 Failsafe 的发现、失败、跳过和预期排除。已有 XML 不证明本次执行 |

按 `NEXT` 续查全部结果。退出码 0 仅表示已检项无发现，1 有违规，2 执行失败，3 仅有待核实项。即使有违规也要处理 `REVIEW`，用源代码、项目契约或测试逐项判定。脚本不可用、解析不全或项目结构不适用时改按对应正文核对，列明检查缺口。自动检查不能替代项目构建和行为验收。

`java` 核对全部手写声明，`doclint` 通过 JDK 或现有构建覆盖测试与生产源码。`tests` 核对行为测试与插件报告。源码索引无法解析外部继承契约时保留待核项。编译级类型验证使用项目原有构建工具。

## 验收与交付

使用根会话，按相同证据分组执行 `record --ids "ID,ID" --status PASSED --via semantic,检查项 --evidence "位置、命令和结论"`。可用 `"@阶段名"` 表示整阶段，仅限证据确实覆盖全组。按计划的 via 逐项验证，`semantic` 代表人工语义审查。缺证用 `UNVERIFIED`，违规用 `FAILED`，不适用用 `NOT_APPLICABLE` 并给依据。多组共用 `record --batch "<会话目录中的 UTF-8 文件>"`，每行以空格分隔 `ID列表 状态 via列表 证据`，最后一列可含空格。复验覆盖旧结论加 `--replace`。
交付前执行 `report --session "<路径>"`。合并报告一次，列实际范围、已读 Skill 与规则组、五种状态数量、关键证据和缺口。未读、待执行、失败、缺失或未验证均不得声称全部通过。会话记录仅在临时目录。
无 Python 3.9+ 或无法运行脚本时按规则旁的 `on` 和 `needs` 手工取同一正文，在会话内记录结果，明确自动检查未运行。逗号表示任一，`+` 表示同时，`*` 表示该 Skill 必选。正文不可读则暂停对应步骤。

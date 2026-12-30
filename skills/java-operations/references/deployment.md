# 容器部署与配置检查

## OPS-001：部署文件
<!-- rule id=OPS-001 phase=deploy on=deployment -->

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
<!-- rule id=OPS-002 phase=deploy on=deployment,collector -->

按项目实际部署版本和生效配置校验，记录检查工具、输入文件、环境及结果。引用其他文件时保留部署环境的相对路径和挂载关系。

| 对象 | 验收依据 |
| --- | --- |
| Compose | 用对应版本的 `docker compose config` 校验部署所用配置组合、变量解析和覆盖顺序。只需验证时使用静默模式，避免输出展开后的凭据 |
| Prometheus | 核对实际 `config.file`、挂载位置及 `rule_files`，不依赖工具默认后缀。用 `promtool check config` 校验采集配置，用 `promtool check rules` 逐一校验实际引用的规则文件。存在规则声明却没有匹配文件时报告缺口 |
| 其他部署与采集系统 | 依据实际平台的配置契约和校验结果，核对最终生效的参数、资源引用及必要权限 |

解析通过只证明相应配置有效。仅执行检查时不启动服务、不修改运行环境。

已获授权的部署验收还要验证实际启动、组件连接、健康状态、关键业务、采集目标、在途工作和停机释放。未执行的环境操作明确列为未验证。

## 参考

- [Compose 配置检查](https://docs.docker.com/reference/cli/docker/compose/config/)
- [Compose 启动就绪](https://docs.docker.com/compose/how-tos/startup-order/)
- [Prometheus 检查工具](https://prometheus.io/docs/prometheus/latest/command-line/promtool/)

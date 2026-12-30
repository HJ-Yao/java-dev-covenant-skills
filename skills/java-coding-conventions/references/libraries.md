# 工具库与映射工具

## LIB-001：依赖选择和归属
<!-- rule id=LIB-001 phase=design on=library,json,utility,time,lombok,money -->

先查 JDK 和已有依赖。JDK 已提供满足契约的 API 时直接调用，缺失能力再检查项目已引入的库。

直接使用的模块显式声明依赖，版本集中管理，核对 JDK/运行形态及许可证等项目已有准入要求。不要为了统一而同时引入功能重叠的多个库。

公共基础类型不依赖业务和框架。领域模型只使用无外部环境依赖的纯计算能力，Redis、调度、Web、MQ 和运行缓存不能作为工具引入模型。

公共纯函数有两个及以上调用点且不依赖领域或框架时，可复用公共工具包中对应工具。只有一个调用点时留在调用处。数据库和网络访问归相应适配器。

## LIB-002：Guava、Commons 与限流
<!-- rule id=LIB-002 phase=code on=utility needs=LIB-001 -->

| 能力 | 约束 |
| --- | --- |
| Guava/Commons 纯集合、字符串等 | 使用实际所需能力，避免自建同义包装 |
| Guava RateLimiter | 单实例速率限制，明确等待或立即拒绝 |
| 本地事件工具 | 不作为持久消息、跨进程或事务可靠交付 |

RateLimiter 的 acquire 可能阻塞，不能用于无预算等待；它不控制在途请求数量，也不保证集群速率。集群需求使用实际共享算法/治理组件，不用“每实例阈值乘实例数”冒充稳定集群保证。

## LIB-003：JSON 和 MapStruct
<!-- rule id=LIB-003 phase=code on=json needs=LIB-001 -->

项目统一主 JSON 方案，协议所需其他库限定在对应适配边界。明确日期、精度、枚举、空值、未知字段和多态反序列化设置，不开放任意类型实例化。

JSON 用于协议，不用于对象克隆或 DTO 到领域模型转换。外部签名协议需要原文时，先保留签名依据再解析，不能重序列化后当原报文。

MapStruct 用于确定的字段映射。配置编译检查以发现未映射字段，仅在项目已确定需要独立映射职责时使用，不为每个 DTO 自动生成映射器。

## LIB-004：Lombok、日期和金额
<!-- rule id=LIB-004 phase=code on=time,lombok,money needs=LIB-001 -->

Lombok 按实际需要选择 getter、构造器等生成能力，避免 @Data 暴露领域 setter 或改变实体相等性。持久身份、值对象及集合的 equals/hashCode 语义由模型决定，不让生成默认值替代设计。

Builder 不能绕过不变量。聚合创建和持久化重建要有清晰路径。生成器不得改变注入方式或让单例保存请求级可变状态。

日期使用项目统一 Java 时间语义，明确业务时区、存储含义和可替换的时钟。金额使用十进制、币种、精度与舍入规则，禁止用浮点数直接表达账务金额。数量和比例带单位。

## LIB-005：验证
<!-- rule id=LIB-005 phase=test on=library,json,utility,time,lombok,money needs=LIB-001 -->

验证新增依赖确实被使用且没有不兼容版本。按用途检查阻塞等待预算、JSON 协议、遗漏映射字段和生成方法语义。纯工具测试边界行为，不测试第三方已实现 API 的简单转发。

## 参考

- [Guava RateLimiter](https://guava.dev/releases/snapshot-jre/api/docs/com/google/common/util/concurrent/RateLimiter.html)：实现时核对项目使用版本，snapshot 文档不用于锁定版本。

# 统一异常、错误码和协议响应

## 目录

- [异常和错误码](#err-001异常和错误码)
  - [公共契约](#公共契约)
  - [构造和命名空间](#构造和命名空间)
  - [失败分类](#失败分类)
  - [检测与文档](#检测与文档)
  - [异常捕获与资源关闭](#异常捕获与资源关闭)
- [边界处理](#err-002边界处理)
  - [HTTP 错误映射](#http-错误映射)
  - [MVC 覆盖与类型安全](#mvc-覆盖与类型安全)
  - [校验提示与响应限制](#校验提示与响应限制)
  - [其他边界](#其他边界)
  - [HTTP 验收](#http-验收)

## ERR-001：异常和错误码

### 公共契约
<!-- rule id=ERR-001.contract phase=design on=exception,error-code,catch -->

新项目或本次授权补齐错误出口时，必须在实现清单提示并补齐下表的公共契约，不因暂时只用一类错误省略统一基类。类型按项目既定模块和包归属放置。存量项目仅在授权范围迁移，已明确允许破坏性调整时直接替换范围内的旧定义与引用，不保留旧接口、旧名称、别名枚举或兼容包装。

| 类型 | 名称与职责 |
| --- | --- |
| 错误契约 | `IErrorCode`，提供 `getCode()`、安全 `getMessage()`、`getCategory()` |
| 根异常 | `BaseException`，抽象 RuntimeException，保存稳定 code、安全 message、错误契约及必要 cause |
| 业务异常 | `BizException`，继承 BaseException |
| 系统异常 | `SystemException`，继承 BaseException |
| 通用错误 | `GlobalErrorCodeEnum`，实现 IErrorCode |
| 失败分类 | `FailureCategoryEnum`，用于边界映射与恢复，不是对外 code 字面量 |
| 领域异常 | `<Context>BizException`，继承 BizException |
| 领域错误 | `<Context>ErrorCodeEnum`，实现 IErrorCode |

领域第一次出现需要异常表达的业务拒绝时创建该领域异常和错误码枚举，后续按错误码扩展；不按每个错误码创建异常子类。相同错误处理语义不增加异常层级。确实需要不同恢复行为的技术异常可以继承 SystemException，不能直接继承 RuntimeException。

**验证**：静态检查阻断自定义异常越过统一基类、错误码裸字符串及业务散抛 RuntimeException。第三方框架自身抛出的标准异常不改造继承体系。内部 IllegalArgumentException、IllegalStateException 等程序错误不能被入口一律当作 400。

### 构造和命名空间
<!-- rule id=ERR-001.code phase=design on=exception,error-code needs=ERR-001.contract -->

- BaseException 及子类构造器仅接收 IErrorCode，或 IErrorCode 与 Throwable；不开放 code/message 裸字符串构造器。构造器校验契约非空，保留原 cause，不拼接请求原文作为公开 message。
- 所有自定义错误码实现必须为枚举。接口本身不能保证实现是枚举，必须通过类型检查和测试验证，不宣称仅凭接口即可保证 code 唯一。
- 错误码值统一为 `<PREFIX>_<NNNN>`，前缀为大写领域英文标识，序号四位十进制。全局保留 COMMON；领域前缀由已有架构负责人或项目维护者登记确认，同一前缀只属于一个错误空间。没有已确认前缀时列为待确认问题，说明已识别的领域、被阻塞的错误定义和推荐前缀，并询问维护者确认；依赖该决定的定义保持待定，不编造批准。
- 同一 code 不分配给另一种错误语义；没有实际错误不预生成占位枚举项，不把每个分类都机械扩成领域错误。错误码迁移同步修改调用方判断、测试及自动文档，不为兼容旧格式绕过本规范校验。
- 全局枚举管理参数、身份、权限、协议、通用系统故障等跨领域错误；领域枚举只定义领域自己的规则拒绝。领域额度、执行预算、资格等业务限制必须由所属领域管理，不能为了跳过前缀确认移入 COMMON；技术限流与领域额度分别归类。不要把 HTTP 状态、broker ACK 或 SDK 对象放入领域错误码。
- 业务规则拒绝使用 BizException 族及相容分类；依赖故障、程序错误、未知执行结果不能伪装为业务拒绝。应用代码禁止散抛 `new RuntimeException("...")`、字符串错误码和仅字符串的自定义异常。

### 失败分类
<!-- rule id=ERR-001.classify phase=design on=exception,error-code,protocol,catch needs=ERR-001.contract -->

目标失败分类使用下表；分类是内部恢复和边界语义，禁止将它用作外部错误码或无条件重试依据。不得把 INVALID_INPUT 等分类名直接当作 COMMON_0001 格式的对外 code。

| 分类 | 含义 | HTTP 默认 | MQ/Job 默认处理 |
| --- | --- | --- | --- |
| INVALID_INPUT | 入站协议或输入不成立 | 400 | 可靠终止，不重试原内容 |
| UNAUTHENTICATED | 入站身份无效 | 401 | 安全终止；技术服务凭证失效不是用户认证拒绝 |
| FORBIDDEN | 无权限 | 403 | 可靠终止 |
| NOT_FOUND | 契约要求存在但确实不存在 | 404 | 默认终止；已定义最终一致等待使用相应暂时分类 |
| CONFLICT | 状态或同键异内容冲突 | 409 | 默认终止；已成功重复按正常结果处理 |
| BUSINESS_REJECTED | 确定业务拒绝 | 422 | 可靠终止，不记系统 ERROR |
| THROTTLED | 技术流量受限 | 429 | 仅安全幂等时按退避计划重试 |
| DEPENDENCY_UNAVAILABLE | 已知暂时依赖故障 | 503 | 仅安全幂等时有界重试 |
| OUTCOME_UNKNOWN | 副作用结果尚未确定 | 已持久受理且有回查契约时 202，否则 503 | 待确认/回查，不直接重做副作用 |
| INTERNAL_ERROR | 未预期程序或基础设施错误 | 500 | 原子性/幂等已保证才有界重试，否则保留人工恢复 |

202 表达受理而非业务完成。客户端适配器只翻译可识别的依赖失败并保留 cause；无法识别的错误保持系统语义。唯一约束冲突只有核实实际约束及请求身份后才可判重复成功，未知 DuplicateKey 不能统一吞掉。

正常查询允许不存在时使用空结果或 Optional；契约要求存在而未找到、规则遭违反时才抛对应业务异常。不用异常跳转正常分支，也不以空对象或零值掩盖系统故障。

**验证**：以实际错误码、分类及对应边界的处理结果验证失败分支，覆盖授权范围内的正常空结果、业务拒绝、依赖故障与未知结果。

### 检测与文档
<!-- rule id=ERR-001.catalog phase=code on=error-code needs=ERR-001.code -->

以应用根包及已登记业务模块为扫描范围，覆盖实际 classpath 和依赖 JAR 中全部自定义 IErrorCode 实现，核对枚举实现、非空 code/message/category、格式、前缀归属和全局唯一；不得只扫描当前源码目录或手工列出的枚举。在应用模块构建验证中执行，重复或非法阻断构建；基础设施启动装配执行同一发现及校验，非法阻止启动。公共基础模块仅提供契约，不反向依赖业务模块，也不负责 Spring 扫描；不以跨应用静态缓存保存扫描结果。

复用框架的 classpath 资源扫描与类元数据读取能力，先按接口继承关系筛选 IErrorCode 候选，再加载候选验证；不能先 Class.forName 全部业务类再过滤，也不手写一套 ClassLoader 或 JAR 遍历框架。实际候选不可加载时明确阻止校验通过并报告其类型；无关类缺少可选依赖不应使错误码发现失败。

缺失目录能力时在基础设施的 `ErrorCodeRegistry` 实现一套应用级发现、校验与目录能力，供构建检查、启动验证及文档生成共同使用。不为每个领域创建扫描器/注册器/导出器，不为此单独建设 starter、远程平台或自定义 Maven 插件。内部辅助逻辑优先留在私有方法，独立的私有数据结构优先用嵌套类型，不为发现、验证、导出各配一个类。错误码文档从同一次发现并校验通过的枚举生成，默认输出至应用模块 `target/generated-docs/error-codes.md`；发布时同步团队既定文档出口，不再手写第二份全量错误字典。验证依赖 JAR 中的枚举、非法格式、重复值、无关类可选依赖缺失、启动拒绝及生成文档的一致性；未运行的任务报告未验证。

### 异常捕获与资源关闭
<!-- rule id=ERR-001.catch phase=code on=catch,close needs=ERR-001.classify -->

仅围绕实际需要恢复、补偿、翻译或补上下文的操作 catch，按可处理类型区分；不把整个业务流程包进无差别兜底，不为了减少 try 而捕获 Throwable。下层翻译保留 cause，仅由负责最终处理的边界记录一次。资源优先 try-with-resources；不支持时由所有者在 finally 关闭，不能由关闭异常掩盖原失败，也不能关闭借用的共享资源。

**验证**：检查异常传播位置、原因链、资源所有权和关闭路径。验证处理与关闭都失败时保留原始错误。

## ERR-002：边界处理

### HTTP 错误映射
<!-- rule id=ERR-002.http phase=code on=http+protocol,http+exception,http+validation needs=ERR-001.classify -->

Spring MVC 的统一异常出口为 `GlobalExceptionHandler`。业务层、领域错误码不依赖 HTTP 类型。处理器明确区分 BizException、SystemException 和未知异常，不能让领域业务拒绝落入 Exception 兜底并返回 500。

| 失败来源 | HTTP/响应 | 日志 |
| --- | --- | --- |
| 请求体、对象及方法参数校验，缺参数、类型不匹配、非法 JSON | 400；全局输入错误枚举及安全字段提示 | WARN，路径、字段与安全原因，不打印输入值和堆栈 |
| BizException 及其领域子类 | 按分类 400/401/403/404/409/422 等；保留对应业务 code 与安全 message | INFO，code、message、业务标识，无堆栈 |
| 未认证/无权限 | 401/403；安全链负责其真实错误入口 | 无效身份或拒绝原因使用安全记录，不记系统 ERROR |
| 路径不存在 | 404，复用全局协议错误枚举 | WARN，安全路径及原因 |
| 方法或内容协商不支持 | 405/406/415，保留 Allow、Accept 等实际必要头 | WARN，协议原因 |
| 受限、依赖故障或系统异常 | 依 ERR-001 分类；保留安全错误码，未知错误使用全局通用说明 | 可恢复受限 WARN，系统故障/恢复耗尽 ERROR 含堆栈 |
| 未知 Exception | 500，不暴露 getMessage()、SQL、凭据或堆栈 | ERROR，脱敏的完整原因链及定位上下文 |

尚未提交的 HTTP 失败响应使用已发布的错误媒体类型和统一包装，包含 code、message、traceId；复用项目已有包装，不并行创建 ErrorResponse/Result 两套同义结构。traceId 从本次有效 MDC/追踪上下文取得，入口确保建立；日志与响应一致，不在异常处理器每次另造 ID。无数据使用既有无数据契约。

### MVC 覆盖与类型安全
<!-- rule id=ERR-002.mvc phase=code on=http+protocol,http+exception,http+validation needs=ERR-002.http -->

按实际 Spring 版本覆盖 MethodArgumentNotValidException、BindException、方法参数校验异常（如 HandlerMethodValidationException）、MissingServletRequestParameterException、类型转换异常、HttpMessageNotReadableException、404 路由/资源未找到、方法不支持、媒体类型不支持或不可接受。不存在于实际版本的类型不引用；404 可能由路由、静态资源处理器或容器错误分派产生，必须用实际 HTTP 请求验证，不能只增加一个不可达处理方法。

选择继承 ResponseEntityExceptionHandler 并覆写其扩展点，或自行声明具体处理器；不能在继承框架内置映射后再重复声明冲突映射。按语义可共用安全映射逻辑，不强制每个框架异常各建一个类或方法；各类型必须保留真实状态、头及字段诊断。

处理器参数采用能表达其能力的具体异常类型。对 ErrorResponse 等接口只能在静态类型保证或 instanceof 已验证时使用，禁止将任意 Exception 无条件强转。显式 ResponseStatusException 保留其已允许的协议语义，使用统一枚举映射，不把未知状态任意改成 400 或泄露原始 reason。

### 校验提示与响应限制
<!-- rule id=ERR-002.message phase=code on=http+protocol,http+exception,http+validation needs=ERR-002.mvc -->

从绑定/校验结果提取外部字段路径与团队确认可公开的具体原因，例如“query 不能为空”“timeout 必须大于 0”，不能仅返回“字段不符合接口约束”。安全提示模板不得插入 validatedValue 等原始敏感输入，不能原样返回 rejectedValue、内部类名、方法签名、解析器堆栈或数据库消息。对象级错误没有字段时返回对应安全契约说明；非法 JSON 无法安全定位字段时允许返回“请求体格式错误”，不伪造字段或暴露解析器原文。

具体原因使用团队确认的安全消息模板及框架的消息解析能力，约束声明与本地化资源同步维护；字段、单位、区间及集合数量必须与真实约束一致，自定义约束也走同一出口。禁止按注解简单类名手写翻译 switch，或从 message arguments 中任取数字猜测上下限。尚未确认安全性的自定义提示先使用已有通用安全说明，并记录缺失模板待补齐，不能回显原始输入或声称已提供具体原因。

同一响应按字段路径、错误码、提示依次稳定排序，缺失的排序项跳过，对相同错误去重。项目未规定上限时最多 10 项、每项 200 字符，超过时提示其余省略；基线记录实际采用值。不另建身份 DTO 或新一套校验框架。格式错误无法安全定位字段时返回全局通用输入说明。方法返回值校验失败属于内部契约错误，使用 500 与 ERROR 堆栈，不当作客户端参数 400。406 等协商失败仍需验证统一错误响应可实际输出，不能只验证状态而留下二次协商错误或空响应。

### 其他边界
<!-- rule id=ERR-002.other phase=code on=protocol,security,rpc,consumer,job needs=ERR-001.classify -->

| 边界 | 责任 |
| --- | --- |
| Servlet Filter、安全链 | 各自错误入口与 MVC 共享响应契约，不假设 Advice 能捕获 |
| RPC | 区分业务失败与框架失败，保留代码及追踪 |
| MQ | 按成功、可重试、可靠终止控制确认，业务拒绝不记 ERROR 堆栈 |
| Job | 报告真实成功、部分失败、失败及恢复位置 |
| 异步线程 | 收集失败反馈所有者，不丢弃 Future，确保上下文正确传播和恢复 |
| 文件或流式响应 | 未提交时按协议处理；已提交时不再写第二份 JSON，按通道契约结束并记录 |

**验证**：RPC、MQ、Job 分别验证自己的边界。异步和流式处理核对失败可见性和输出次数。

### HTTP 验收
<!-- rule id=ERR-002.test phase=test on=http+protocol,http+exception,http+validation needs=ERR-002.message check=tests -->

实际 HTTP 覆盖业务子类拒绝、系统异常、未知错误、字段校验、缺参数、错误类型/JSON、404/405/406/415、必要头、traceId 一致及敏感信息；字段校验断言外部字段和具体安全原因，不能只断言字段出现。覆盖多错误稳定顺序/去重/上限、敏感输入不回显及返回值校验失败为 500；用日志断言验证级别、脱敏与堆栈次数，不只直接调用处理器方法。检查字段单位和区间、自定义约束的安全提示。

## 参考

- [Spring MVC 异常机制](https://docs.spring.io/spring-framework/reference/web/webmvc/mvc-servlet/exceptionhandlers.html)

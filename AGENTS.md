# AGENTS.md

本文件为 Codex（Codex.ai/code）在本仓库中开展代码工作提供指导。

## 仓库简介

这是一个 Spring Boot 3.5 项目模板，使用 Java 21 和 Gradle，供复制或派生后开发实际服务。
模板集成了典型内部服务所需的基础组件，包括 Web、Nacos 配置与服务发现、OpenFeign、Redis、
两套 MyBatis 配置、带链路追踪 ID 的 Log4j2 异步日志、Actuator、Prometheus 和 OpenAPI。
配置文件通过大量注释（主要为中文）说明各项配置的原因。修改配置时应保留这种注释风格，
因为这些说明是本模板的主要价值。

## 约束（始终适用）

1. **编写任何代码前**，先检查当前变更是否已有 OpenSpec 提案，查看 `openspec/changes/<change-id>/`
   下的 `proposal.md`、`design.md` 和 `tasks.md`。如果缺少这些文档，先使用 `openspec-propose`
   技能创建。如果提案已存在但需要修订，使用 `openspec-update-change` 技能。仅当用户明确要求直接
   处理且修复十分简单、不涉及规范时，才可跳过此步骤。
2. **禁止在写完 OpenSpec 文档后自动接着写代码。** proposal/design/tasks 等文档写完（或改完）后必须
   停下来，把变更内容交给用户人工检查确认；只有在用户明确表示"确认"、"可以了"、"开始实现"之类的
   继续指令后，才能进入编码阶段。不能因为文档已经"生成完毕"、状态显示 `ready`/`All artifacts
   complete` 就默认视为已获批准而自行往下推进实现。
3. **每个 Java 类都需要类级注释**，说明其用途和职责。**每个非简单方法**都需要方法注释，
   例如包含业务逻辑、不直观的控制流，或需要跟踪执行过程才能理解的方法。如果某段代码的意图
   难以从代码本身看出，还应添加行内注释说明执行逻辑。注释的密度和详略可参考
   `MybatisPlusConfig`、`TraceIdFilter` 和 `RedisConfig`。取值、赋值等简单方法可省略注释。
4. **所有编写的文档一律使用中文，不使用英文**（如 OpenSpec 的 `proposal.md`/`design.md`/`tasks.md`、
   代码注释、README 等说明性文档）。代码本身的标识符（类名、方法名、变量名）、日志格式、配置
   键名等技术标识符仍按语言/框架惯例使用英文，仅文档性文字内容需要用中文书写。
5. **Git 提交信息遵循 Conventional Commits 规范，且 `scope` 必填**：格式固定为
   `<type>(<scope>): <subject>`，不写成省略 `scope` 的 `<type>: <subject>`。常用 `type` 有
   `feat`（新功能）、`fix`（修复）、`docs`（仅文档改动，含 OpenSpec 文档）、`refactor`
   （不改变行为的重构）、`perf`（性能优化）、`test`（测试相关）、`build`（构建/依赖，如
   `build.gradle`）、`ci`、`chore`（杂项）、`revert`（回滚）。`scope` 用改动所在的模块/包名
   （如 `redis`、`thread-pool`、`mybatis`、`openfeign`、`config`、`openspec`、`gradle`
   等），改动横跨多个模块、找不到合适单一 `scope` 时才允许省略括号退化为 `<type>: <subject>`。
   破坏性变更在 `type`/`scope` 后加 `!`（如 `feat(redis)!:`）或在正文/脚注写
   `BREAKING CHANGE:` 说明。`type`/`scope`/`!` 这些是规范固定的英文关键字，不受第 4 条
   "文档一律中文"约束；`subject` 及提交正文（body/footer）按第 4 条用中文书写即可。一次提交
   只做一件逻辑上独立的事，避免把无关改动混进同一条提交信息里。
6. **提交信息中不要包含 `Co-Authored-By: Codex Sonnet 5 <noreply@anthropic.com>` 这类署名脚注**。
   这条覆盖 Codex 默认会在提交信息末尾追加该署名的行为——本仓库的提交信息到 `footer`
   为止即可，不再额外加这一行。

## 内容语言、编码风格与命名

所有文件中的自然语言内容均使用中文，包括文档、注释、日志、用户可见文本、提交说明及新增配置中的描述。命令、路径、代码标识符、协议字段和第三方 API 名称等技术字面量保留原文。Java 类名、接口名、枚举名、`record` 名、方法名和字段名严禁使用中文字符，必须遵循英文命名约定；该规则同样适用于测试类、测试方法和测试夹具。

遵循 `.editorconfig`：使用 UTF-8、LF 行尾、Java 四空格缩进，Java 单行不超过 120 个字符。类名使用 `UpperCamelCase`，方法和变量使用 `lowerCamelCase`，常量使用 `UPPER_SNAKE_CASE`。公共 API 的用途或约定不明显时，应添加中文 Javadoc。新增弃用警告应直接解决，不要大范围抑制。

注意：
1. Java代码编写必须有完善的类、方法、业务功能注释。
2. git提交需要详细功能点，123列出来

### Java 编码强制约束

1. **变量必须使用显式 Java 类型。** 禁止使用 `var` 声明变量。
2. **编码前必须整理 OpenSpec 需求文档。** 对于 OpenSpec 管理的变更，先核对现有代码和相关规范，
   在对应的 `proposal.md`、`design.md`、`tasks.md` 及适用的增量规范中明确需求范围、预期行为、
   实现方案和验收场景。文档缺失或过期时先补齐或更新，待用户确认后再编码。
3. **编码后必须逐项核对实现与 OpenSpec。** 修改代码或完成任务后，对照已确认的需求、设计、
   验收场景和任务清单，检查实际功能、边界条件和错误处理是否一致，并结合相关测试验证。
4. **代码先变更时必须回补 OpenSpec。** 若本次只修改了代码，必须回查对应的规范文档，并同步
   已获确认但尚未记录的行为、设计、任务或验收场景。若实现偏离已确认的需求，先指出差异，
   按原需求修正实现，或将需求变更写入 OpenSpec 并等待用户确认后继续。

## 构建、运行与测试

所有命令均通过 Gradle Wrapper 执行。在 Bash 中使用 `./gradlew`，在 PowerShell 中使用
`.\gradlew.bat`。

```
./gradlew build              # 编译、测试并打包
./gradlew bootRun             # 在本地运行应用（端口 34567）
./gradlew test                # 运行全部测试
./gradlew test --tests "com.example.template.mybatis.SystemMetaObjectTest"   # 运行单个测试类
./gradlew test --tests "*SystemMetaObjectTest.testObject"                    # 运行单个测试方法
```

`build.gradle` 中的 `java.toolchain.languageVersion` 将 Java 工具链固定为 21。
`gradle.properties` 中的 `org.gradle.java.home` 指向本地 JDK 路径，如果本机的安装位置不同，
需要更新该配置。

**大多数 `@SpringBootTest` 测试依赖正在运行的本地基础服务**，包括 `127.0.0.1:3306` 上的 MySQL
（数据库 `test`，用户名 `root`，密码 `mysql`）、`127.0.0.1:6379` 上的 Redis（数据库编号 5，
密码 `redis`）和 `127.0.0.1:8848` 上的 Nacos。`application.yml` 中的 Nacos 配置和服务发现均为
`enabled: true`。配置通过 `optional:nacos:...` 导入，因此 Nacos 不可用时应用仍可启动，
但 `@EnableDiscoveryClient` 注册服务时仍需要连接 Nacos。不依赖 Spring 上下文的测试（如
`SystemMetaObjectTest`）可以独立运行。`application.yml` 中的 `spring.profiles.active`
默认值为 `prod`，其中的数据源和 Redis 配置值供本地开发占位使用。

项目仅通过 `.editorconfig` 配置代码格式，默认使用 4 空格缩进、LF 换行和 UTF-8 编码，
YAML 使用 2 空格缩进。Java 编译启用了 `-Xlint:deprecation`。编码错误会导致编译失败，
静态检查警告不会中断编译。

## 架构

### 并行使用两套 MyBatis（用于对比和演示）

- `mybatis.mapper` 和 `mybatis.entity` 使用原生 MyBatis，手写 SQL 位于
  `src/main/resources/mybatis/mapper/*.xml` 中，例如 `BatchTestMapper` 对应的 `BatchTestMapper.xml`。
  `query`、`queryOptimal`、`queryOptimalJoin`、`queryOptimalAssociate` 和 `queryOptimalPrimaryId`
  用于比较不同的分页和联表策略。具体行为以 XML 中的 SQL 为准。
- `mybatis.plus.mapper` 使用 MyBatis-Plus 的 `BaseMapper<T>` 接口，无需 XML，例如
  `BatchTestPlusMapper`。

应用启动类中的 `@MapperScan(basePackages = "com.example.template", annotationClass = Mapper.class)`
统一扫描两套 Mapper，接口只需标注 `@Mapper`。驼峰命名映射、插件注册等 MyBatis 全局设置位于
`src/main/resources/mybatis/mybatis.conf`，通过 `mybatis-plus.config-location` 加载。
`global-config.db-config.id-type` 等 MyBatis-Plus 专属设置由 `application.yml` 管理，
因为 `mybatis.conf` 不支持这些设置。`ExecutorDurationInterceptor` 作为 MyBatis 插件在
`mybatis.conf` 中注册，无需注册为 Spring Bean，用于记录每条语句的执行耗时。
`MybatisPlusConfig` 注册分页拦截器，使基于 `IPage` 或 `Page` 的查询实际执行分页。

### 链路追踪 ID 传递

Servlet 过滤器 `TraceIdFilter` 读取或生成 `X-Trace-Id`，并将其写入当前请求的 Log4j2
`ThreadContext`（MDC）。`OpenFeignConfig` 中的 `RequestInterceptor` 从 MDC 读取该值，
并将其写入发出的 Feign 请求头，使链路追踪 ID 随服务调用传递。异步任务默认不会继承
`ThreadContext`，因此由 `MdcTaskDecorator` 和 `MdcExecutorWrapper` 在线程池任务执行时传递 MDC。
新增涉及 `ThreadContext` 的代码时，务必在 `finally` 块中清理上下文，避免线程复用导致链路追踪 ID
泄漏到无关请求中。

### 日志

项目使用 Log4j2，并在 `build.gradle` 的 `configurations.configureEach` 中显式排除 Logback。
`log4j2.component.properties` 通过 `AsyncLoggerContextSelector` 启用全局异步日志，底层由
LMAX Disruptor 支持。`application.yml` 指向 `log4j2-spring.xml`。由于全局配置已使所有日志
异步处理，为各输出器显式添加 `<Async>` 包装的 `log4j2-spring-async.xml` 仅作为配置参考保留。

### Feign / OpenFeign

`OpenFeignConfig` 将链路追踪 ID 和 `Authorization` 请求头转发到下游调用。
`FeignHttpClientConfig` 将带连接池的 HttpClient5 配置为 Feign 的 `Client`。
该类的 `@Configuration` 已被注释，项目中也没有通过 `@Import` 引入它，因此当前只作为参考，
未纳入 Spring Bean 配置。需要为 Feign 使用带连接池的 HttpClient5 时，请显式启用该配置类。

### Redis

`RedisConfig` 创建 `RedisTemplate<String, Object>`，键使用字符串，值通过 Jackson 序列化为 JSON。
`activateDefaultTyping` 将多态类型信息写入存储的 JSON，并将允许的包限制为 `com.example` 和
`java.util`，以降低反序列化利用链的风险。为确保正确反序列化，新增的缓存类型必须位于
`com.example` 包下，或为 `java.util` 中的集合类型。

### API 文档

项目使用 Spring Boot 3.5，因此将 springdoc-openapi 固定在 2.x。springdoc-openapi 3.x 面向
Spring Boot 4。`springdoc.packages-to-scan` 将扫描范围限定为 `com.example.template.controller`。
Swagger UI 位于 `/swagger-ui.html`，配置已禁用在线试用功能。

### Actuator

通过 `management.endpoints.access.default: none` 默认禁用端点访问，按允许列表开放端点。
仅暴露 `health`、`info`、`prometheus` 和 `metrics`，各端点均显式设为 `unrestricted`。
新增端点默认隐藏，必须同时配置暴露范围和访问级别才会对外开放。

## OpenSpec

本仓库已配置 OpenSpec 技能，包括 `openspec-propose`、`openspec-apply-change`、
`openspec-update-change`、`openspec-sync-specs`、`openspec-archive-change` 和 `openspec-explore`。
目前 `openspec/changes/` 和 `openspec/specs/` 为空，没有进行中的提案。需要提出、实施或归档由
规范驱动的变更时，应使用相应技能遵循工作流程。

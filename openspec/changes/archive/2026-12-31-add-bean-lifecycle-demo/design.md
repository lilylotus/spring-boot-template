# Bean 生命周期演示设计

## 背景

仓库使用 Spring Boot 3.5 和 Java 21，应用启动类会启用组件扫描、服务发现和 Mapper 扫描。演示直接使用同一套 Spring Framework 依赖，由测试创建专用容器，以便在开发机上反复运行。

## 设计目标

- 用同一个普通单例呈现从读取定义到销毁的主流程，并能定位每条日志对应的回调类或目标 Bean 方法。
- 覆盖普通单例流程和约定的条件场景。Spring Boot 启动器、特定 Web 作用域、AOT 处理和工厂产品的生命周期是此演示的范围边界。

## 设计决策

### 显式加载定义并注册演示组件

测试通过 `AnnotationConfigApplicationContext` 创建容器。目标类使用 `@Component` 声明 Bean 名，并通过 `@Profile("bean-lifecycle-demo")` 限定在演示环境。入口只在独立容器中启用该配置档案，再通过 `context.register(LifecycleDemoBean.class)` 显式注册目标类。刷新前从注册表读取注解定义，记录 `registerAnnotatedBean`、Bean 名、类名和作用域。直接注册组件类使 Spring 仍能通过 `@Autowired` 选择目标构造器和解析依赖。显式刷新和关闭容器，分别触发创建和销毁。

使用容器内的记录器集中收集真实回调并输出带序号的轨迹。目标类的静态初始化块作为 JVM 探针，构造器作为对象实例化探针。静态探针所需的当前运行记录上下文只在同步刷新期间绑定，并在退出时释放。类加载器可能提前解析类，解析时机与静态代码执行时机分别说明。

### 扩展点和实现位置

每种独立注册的处理器和监听器各有自己的类。实例化前、构造器候选、实例化后、属性处理、初始化前和初始化后分别使用只观察相应方法的处理器类。Spring 会直接在目标实例上调用感知接口及其初始化和销毁方法，因此这些回调由同一个目标类实现。

| 阶段 | 观察点 |
| --- | --- |
| 元数据加载 | 注册注解定义后记录元数据，独立的 `BeanDefinitionRegistryPostProcessor` 观察定义注册表，独立的 `BeanFactoryPostProcessor` 在实例化前写入 `message` 属性值以及 `customInit`、`customDestroy` 方法名。 |
| 实例化 | 分别观察 `postProcessBeforeInstantiation` 和 `determineCandidateConstructors`，让 Spring 继续默认流程。目标 Bean 通过 `@Autowired` 构造器接收依赖，并记录静态初始化和构造器执行。 |
| 定义后处理和依赖注入 | `MergedBeanDefinitionPostProcessor` 接收已合并定义。在普通创建路径中，该回调发生在构造之后、属性填充之前。分别观察 `postProcessAfterInstantiation` 和 `postProcessProperties`，随后由容器调用定义属性对应的 setter。 |
| 容器感知 | 目标 Bean 记录 `BeanNameAware`、`BeanClassLoaderAware`、`BeanFactoryAware`，以及环境、占位符解析器、资源加载器、事件发布器、消息源和应用上下文对应的感知回调。 |
| 初始化 | 从初始化前后处理器中观察 `postProcessBeforeInitialization` 和 `postProcessAfterInitialization`。使前置观察排在常规注解处理前，以显示 `@PostConstruct`、`InitializingBean.afterPropertiesSet`、定义中的自定义初始化方法的顺序。三个回调使用不同方法名。 |
| 就绪与启动 | 目标 Bean 记录 `SmartInitializingSingleton.afterSingletonsInstantiated` 与 `SmartLifecycle.start`，独立监听器记录 `ContextRefreshedEvent`。 |
| 关闭与销毁 | 独立监听器记录 `ContextClosedEvent`，目标 Bean 记录 `SmartLifecycle.stop`。销毁处理器在登记销毁工作时观察 `requiresDestruction`，关闭阶段再记录 `postProcessBeforeDestruction`。随后观察 `@PreDestroy`、`DisposableBean.destroy` 和定义中的自定义销毁方法。三个销毁回调使用不同方法名。 |

### 有条件触发的扩展点

- 用独立的 `SmartInstantiationAwareBeanPostProcessor` 类型观察类，对尚未创建的延迟单例执行类型查询，记录 `predictBeanType`。同轮刷新期间可能还有其他类型探测，日志保留实际调用次数。若依赖版本也会调用类型确定回调，记录实际调用。
- 在另一个容器中创建两个通过 setter 互相依赖的单例，仅在该容器显式允许循环引用。单独的提前引用处理器记录 `getEarlyBeanReference` 并原样返回实例，验证注入得到的是同一个对象。
- 对独立目标定义，先让容器完成实例化和合并定义后处理，再从注册表移除定义，由合并定义处理器记录 `resetBeanDefinition`。
- 上述场景使用专用目标名。容器正常创建单例时，处理器返回原值或相应的默认返回值，继续后续阶段。

### 观察和验证入口

提供同包 JUnit 测试，通过 `./gradlew test --tests "*BeanLifecycleDemoTest" --info` 或 IDE 运行并查看完整轨迹。断言定义来自注解元数据、默认配置档案下跳过演示目标，以及关键事件的相对顺序、构造依赖、属性值、单例就绪顺序和销毁次数。每次运行新建容器并确保关闭。

`docs/bean-lifecycle-flow.md` 对照实际测试日志，列出各实现类、回调方法、调用者、入参、可见状态及返回值或副作用，并说明三个独立场景的触发条件。

### 中文代码注释

- 为本次新增或修改的每个 Java 类、方法及构造器编写中文说明，覆盖演示目标、独立处理器和监听器、记录器及测试。类级注释说明职责和所在阶段，方法注释说明用途、输入及执行结果。
- 每个生命周期回调应说明由谁调用、在什么阶段及何种条件下触发，以及执行时能读取或修改哪些状态。对有返回值的处理器，解释返回 `null`、`true` 或原对象时，Spring 如何继续后续流程。
- 在关键代码段旁说明编写原因和执行逻辑，重点覆盖注解定义注册与类初始化的区别、配置档案隔离、工厂后处理器如何关联属性和自定义回调、处理器排序、注入状态、记录上下文的绑定和清理、提前引用触发条件及关闭容器后的销毁顺序。

## 风险与处理

- 类型检查、销毁资格检查等回调的次数以及框架内部组件的顺序可能随版本变化。处理器按目标名筛选，测试只固定主流程的关键相对顺序。
- JVM 静态初始化在同一类加载器内只发生一次。测试分别验证类初始化事件的首次出现与容器每次都执行的实例回调，不依赖 JUnit 方法执行顺序。

## 参考资料

- [Spring Framework 的 Bean 生命周期回调说明](https://docs.spring.io/spring-framework/reference/core/beans/factory-nature.html)
- [Spring Framework 6.2 的实例创建与属性填充源码](https://github.com/spring-projects/spring-framework/blob/6.2.x/spring-beans/src/main/java/org/springframework/beans/factory/support/AbstractAutowireCapableBeanFactory.java)

# Spring Bean 生命周期钩子与数据流

演示目标 [LifecycleDemoBean](../src/main/java/com/example/template/bean/LifecycleDemoBean.java) 通过 `@Component` 声明 Bean 名 `lifecycleDemoBean`。运行入口在独立容器中启用 `bean-lifecycle-demo` 配置档案，再显式注册目标类。`@Profile` 使默认配置档案下的组件扫描跳过它。

每条日志由 [LifecycleTrace](../src/main/java/com/example/template/bean/LifecycleTrace.java) 记录，包含场景、递增序号、Bean 名、操作或回调名和当时的状态。以下回调顺序取自注解版本 [BeanLifecycleDemoTest](../src/test/java/com/example/template/bean/BeanLifecycleDemoTest.java) 的运行记录。

## 普通单例的数据如何传递

`BeanDefinition` → 解析后的类型和构造器候选 → 原始实例 → 已注入的实例 → 初始化后暴露的单例 → 关闭和销毁回调。

### 定义、构造与属性注入

| 实现类与操作 | Spring 传入的数据 | 该阶段的结果 |
| --- | --- | --- |
| [BeanLifecycleDemo](../src/main/java/com/example/template/bean/BeanLifecycleDemo.java) · `registerAnnotatedBean` | 演示入口将目标类交给 `AnnotationConfigApplicationContext.register` | Spring 根据注解生成 `AnnotatedGenericBeanDefinition`。此时可读取 Bean 名、类名和作用域，尚未创建目标实例。 |
| [DefinitionRegistryObserver](../src/main/java/com/example/template/bean/DefinitionRegistryObserver.java) · `postProcessBeanDefinitionRegistry` | `BeanDefinitionRegistry` | 按名称读取定义和类名。该阶段可注册或修改定义，示例只读取。 |
| [FactoryDefinitionObserver](../src/main/java/com/example/template/bean/FactoryDefinitionObserver.java) · `postProcessBeanFactory` | `ConfigurableListableBeanFactory` | 写入定义属性 `message` 和自定义方法名 `customInit`、`customDestroy`。属性在填充阶段传给 setter，两个方法名在初始化和销毁时分别使用。 |
| [BeforeInstantiationObserver](../src/main/java/com/example/template/bean/BeforeInstantiationObserver.java) · `postProcessBeforeInstantiation` | 已解析的类型和 Bean 名 | 返回 `null`，继续默认创建。返回替代对象时，Spring 会跳过常规构造、属性填充和初始化，只继续初始化后处理。 |
| [CandidateConstructorsObserver](../src/main/java/com/example/template/bean/CandidateConstructorsObserver.java) · `determineCandidateConstructors` | 目标类型和 Bean 名 | 返回 `null`，交给后续处理器选候选。当前由注解处理器识别 `@Autowired` 构造器，Spring 随后解析记录器和演示依赖。 |
| [LifecycleDemoBean](../src/main/java/com/example/template/bean/LifecycleDemoBean.java) · 静态块及构造器 | JVM 在目标类首次初始化时执行静态块，Spring 为构造器提供已解析的依赖 | 同一类加载器中静态块仅执行一次。每次新建演示容器仍会创建新实例，构造器执行时 `message` 为 `null`。 |
| [MergedDefinitionObserver](../src/main/java/com/example/template/bean/MergedDefinitionObserver.java) · `postProcessMergedBeanDefinition` | `RootBeanDefinition`、实例的类型和 Bean 名 | 回调处于普通创建路径的构造之后、属性填充之前。可读取合并后的定义及类型以准备注入或回调元数据。 |
| [AfterInstantiationObserver](../src/main/java/com/example/template/bean/AfterInstantiationObserver.java) · `postProcessAfterInstantiation` | 原始实例和 Bean 名 | 构造器依赖已可用，`message` 仍为 `null`。返回 `true` 允许继续属性填充。 |
| [PropertyValuesObserver](../src/main/java/com/example/template/bean/PropertyValuesObserver.java) · `postProcessProperties` | 待应用的 `PropertyValues`、原始实例和 Bean 名 | 读取工厂后处理器写入的值，返回原集合。Spring 接着调用 `LifecycleDemoBean.setMessage`，把值写入实例。 |

### 容器感知、初始化与就绪

| 实现类与操作 | Spring 传入的数据 | 该阶段的结果 |
| --- | --- | --- |
| `LifecycleDemoBean` · `setBeanName`、`setBeanClassLoader`、`setBeanFactory` | BeanFactory 依次提供 Bean 名、类加载器和 BeanFactory | 目标可读取自身注册信息及工厂。 |
| `LifecycleDemoBean` · `setEnvironment`、`setEmbeddedValueResolver`、`setResourceLoader`、`setApplicationEventPublisher`、`setMessageSource`、`setApplicationContext` | 应用上下文的感知处理器依次提供环境、值解析器、资源加载器、事件发布器、消息源和应用上下文 | 这些感知回调发生在属性填充之后、目标初始化之前。示例记录收到的对象类型。 |
| [BeforeInitializationObserver](../src/main/java/com/example/template/bean/BeforeInitializationObserver.java) · `postProcessBeforeInitialization` | 已填充属性的实例和 Bean 名 | 读取已注入的 `message`，返回原实例。该观察器先于负责 `@PostConstruct` 的处理器执行。 |
| `LifecycleDemoBean` · `postConstruct` → `afterPropertiesSet` → `customInit` | Spring 依次依据 `@PostConstruct`、`InitializingBean` 和定义中的自定义初始化方法名调用 | 三个方法都可访问注入完成后的实例。方法名称不同，所以三个回调分别执行。 |
| [AfterInitializationObserver](../src/main/java/com/example/template/bean/AfterInitializationObserver.java) · `postProcessAfterInitialization` | 完成初始化的实例和 Bean 名 | 返回原实例。该位置还允许处理器返回包装对象，后续调用者将使用容器最终暴露的实例。 |
| [BeforeDestructionObserver](../src/main/java/com/example/template/bean/BeforeDestructionObserver.java) · `requiresDestruction` | 正在判断是否需要登记销毁处理的实例 | 对演示目标返回 `true`。普通单例日志在初始化后记录此检查，容器在此时登记后续销毁工作。 |
| `LifecycleDemoBean` · `afterSingletonsInstantiated` → `start` | BeanFactory 通知普通非延迟单例已完成创建，随后生命周期处理器触发自动启动 | `SmartLifecycle.start` 将 `running` 改为 `true`，`isRunning` 向容器提供状态。 |
| [RefreshedEventObserver](../src/main/java/com/example/template/bean/RefreshedEventObserver.java) · `onApplicationEvent` | `ContextRefreshedEvent` | 自动启动结束后记录刷新事件，随后演示入口通过 `getBean` 取到已就绪的单例。 |

### 关闭与销毁

| 实现类与操作 | Spring 传入的数据 | 该阶段的结果 |
| --- | --- | --- |
| [ClosedEventObserver](../src/main/java/com/example/template/bean/ClosedEventObserver.java) · `onApplicationEvent` | `ContextClosedEvent` | 容器先发布关闭事件，再通知生命周期组件停止。 |
| `LifecycleDemoBean` · `SmartLifecycle.stop` | 生命周期处理器触发停止，带回调的默认方法委托到目标的 `stop()` | `running` 改为 `false`，停止完成后容器进入单例销毁。 |
| `BeforeDestructionObserver` · `postProcessBeforeDestruction` | 待销毁的实例和 Bean 名 | 记录真正的销毁前处理；目标仍可访问其字段及持有的依赖。 |
| `LifecycleDemoBean` · `preDestroy` → `destroy` → `customDestroy` | Spring 依次依据 `@PreDestroy`、`DisposableBean` 和定义中的自定义销毁方法名调用 | 三个回调依次执行，完成目标实例的清理。 |

## 有条件触发的钩子

| 实现类与操作 | 触发条件与传入数据 | 返回值或结果 |
| --- | --- | --- |
| [TypePredictionObserver](../src/main/java/com/example/template/bean/TypePredictionObserver.java) · `predictBeanType` | 容器匹配尚未实例化的延迟单例类型，传入候选类型和 Bean 名。刷新过程也可能多次探测。 | 返回 `null`，容器继续类型推断。定向测试核对显式查询触发回调，但没有创建目标实例。 |
| `TypePredictionObserver.determineBeanType` | 当容器走到需要确定最终暴露类型的代码路径时，传入候选类型和 Bean 名。 | 返回原类型。当前的类型查询场景观察到的是 `predictBeanType`，日志只有框架实际调用的方法。 |
| [EarlyReferenceObserver](../src/main/java/com/example/template/bean/EarlyReferenceObserver.java) · `getEarlyBeanReference` | 专用容器允许循环引用，第二个 Bean 的 setter 注入回查第一个正在创建的 Bean。Spring 传入原始实例和名称。 | 保存并返回原实例，第二个 Bean 注入的引用与最终从容器获得的第一个 Bean 是同一个对象。 |
| `MergedDefinitionObserver.resetBeanDefinition` | 已处理过合并定义、并完成实例化的目标被移除，注册表向处理器传入被重置的 Bean 名。 | 示例记录重置事件。缓存元数据的实现可在此清理对应条目；测试也核对旧单例已从工厂移除。 |

## 查看运行记录

```powershell
.\gradlew.bat test --tests "*BeanLifecycleDemoTest" --info
```

在 IDE 运行同名测试也能看到完整轨迹。连续运行两个独立容器时，可以看到第二个容器仍执行构造、注入、初始化和销毁，JVM 静态初始化只出现在首次运行。

普通单例日志节选如下，编号来自同一次运行。

```text
[普通单例 01] lifecycleDemoBean registerAnnotatedBean | 定义类型=AnnotatedGenericBeanDefinition，类名=com.example.template.bean.LifecycleDemoBean，作用域=singleton
[普通单例 03] lifecycleDemoBean postProcessBeanFactory | message=工厂后处理器写入的属性值，初始化方法=customInit，销毁方法=customDestroy
[普通单例 07] lifecycleDemoBean constructor | 已收到构造器依赖，message=null
[普通单例 11] lifecycleDemoBean setMessage | 已注入 message=工厂后处理器写入的属性值
[普通单例 24] lifecycleDemoBean customInit | Bean 定义指定的初始化回调
[普通单例 26] lifecycleDemoBean requiresDestruction | 目标需要销毁前处理
[普通单例 33] lifecycleDemoBean postProcessBeforeDestruction | 目标仍可访问，开始销毁前处理
[普通单例 36] lifecycleDemoBean customDestroy | Bean 定义指定的销毁回调
```

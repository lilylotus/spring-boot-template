package com.example.template.bean;

import org.springframework.beans.factory.annotation.AnnotatedBeanDefinition;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

/**
 * 组装普通单例演示所需的隔离容器，统一控制注解定义注册、刷新、观察及关闭时机。
 */
final class BeanLifecycleDemo {

    static final String BEAN_NAME = "lifecycleDemoBean";
    static final String DEMO_PROFILE = "bean-lifecycle-demo";
    static final String PROCESSED_MESSAGE = "工厂后处理器写入的属性值";

    /**
     * 工具入口通过静态方法运行，无需创建入口实例。
     */
    private BeanLifecycleDemo() {
    }

    /**
     * 从组件注解注册目标定义，在显式关闭容器前获取已经完成依赖和属性注入的目标。
     * 返回已销毁的目标实例，供测试比较不同容器是否创建了不同对象。
     */
    static LifecycleDemoBean run(LifecycleTrace trace) {
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            // 仅为演示容器启用配置档案。注册阶段读取组件注解，实例由 refresh 阶段创建。
            context.getEnvironment().setActiveProfiles(DEMO_PROFILE);
            context.register(LifecycleDemoBean.class);
            AnnotatedBeanDefinition definition = (AnnotatedBeanDefinition) context.getBeanDefinition(BEAN_NAME);
            trace.record(BEAN_NAME, "registerAnnotatedBean", "定义类型=" + definition.getClass().getSimpleName()
                    + "，类名=" + definition.getMetadata().getClassName()
                    + "，作用域=" + (definition.isSingleton() ? "singleton" : definition.getScope()));

            registerObservers(context, trace);
            trace.duringRefresh(context::refresh);

            LifecycleDemoBean bean = context.getBean(BEAN_NAME, LifecycleDemoBean.class);
            trace.record(BEAN_NAME, "getBean", "刷新后取得已初始化的单例");
            return bean;
        }
    }

    /**
     * 在刷新前为当前演示容器注册目标 Bean 的构造器依赖和各阶段的观察器。
     * 工厂后处理器在实例创建前读取或修改定义，Bean 后处理器观察实例创建、注入、初始化和销毁，
     * 事件监听器则记录容器完成刷新和开始关闭的时点。所有观察器使用同一个记录器。
     *
     * @param context 目标 Bean 定义已注册、尚未刷新的独立演示容器
     * @param trace 本次演示共用的记录器，由目标 Bean 和各观察器记录带序号的真实回调
     */
    private static void registerObservers(AnnotationConfigApplicationContext context, LifecycleTrace trace) {
        // 将已有的记录器注册为可注入的 Bean，让目标与观察器共用同一条事件轨迹。
        context.registerBean(LifecycleTrace.class, () -> trace);
        // 注册目标构造器的另一个依赖，由 Spring 按类型解析并传给 @Autowired 构造器。
        context.registerBean(LifecycleDemoDependency.class);

        // 直接将两个处理器实例交给容器。刷新时先处理注册表，再执行普通工厂后处理。
        // 注册表处理器读取目标 BeanDefinition，记录已注册的类名，此时还未创建实例。
        context.addBeanFactoryPostProcessor(new DefinitionRegistryObserver(trace));
        // 工厂处理器向目标定义写入 message 以及 customInit、customDestroy 方法名。
        context.addBeanFactoryPostProcessor(new FactoryDefinitionObserver(trace));

        // 以下处理器作为 Bean 定义注册。Spring 在刷新时发现它们，并结合优先级建立回调链。
        // 实例化前记录已解析的目标类型，返回 null 让容器继续默认创建。
        context.registerBean(BeforeInstantiationObserver.class, () -> new BeforeInstantiationObserver(trace));
        // 记录 Spring 查询候选构造器的时点，将实际构造器选择交给后续的 @Autowired 处理器。
        context.registerBean(CandidateConstructorsObserver.class, () -> new CandidateConstructorsObserver(trace));
        // 观察目标的合并定义。普通创建路径中，Spring 在调用构造器后、填充属性前触发此回调。
        context.registerBean(MergedDefinitionObserver.class, () -> new MergedDefinitionObserver(trace, BEAN_NAME));
        // 检查刚创建的原始实例，此时构造器依赖已就绪，message 仍未写入。
        context.registerBean(AfterInstantiationObserver.class, () -> new AfterInstantiationObserver(trace));
        // 查看即将传给 setter 的属性值，并原样交还给容器继续填充。
        context.registerBean(PropertyValuesObserver.class, () -> new PropertyValuesObserver(trace));
        // 在属性填充和容器感知回调之后、@PostConstruct 之前记录实例状态。
        context.registerBean(BeforeInitializationObserver.class, () -> new BeforeInitializationObserver(trace));
        // 在三个初始化回调完成之后记录实例，并将原实例继续交给 Spring。
        context.registerBean(AfterInitializationObserver.class, () -> new AfterInitializationObserver(trace));
        // 观察销毁资格检查，并在容器关闭时记录实际的销毁前回调。
        context.registerBean(BeforeDestructionObserver.class, () -> new BeforeDestructionObserver(trace));

        // 直接添加监听器实例，记录生命周期组件自动启动后的 ContextRefreshedEvent。
        context.addApplicationListener(new RefreshedEventObserver(trace));
        // 记录 ContextClosedEvent。正常关闭时，该事件先于组件停止和单例销毁。
        context.addApplicationListener(new ClosedEventObserver(trace));
    }
}

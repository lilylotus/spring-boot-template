package com.example.template.bean;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.support.BeanDefinitionBuilder;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 使用可独立刷新的本地容器展示真实生命周期轨迹，并核对关键事件的相对顺序。
 */
class BeanLifecycleDemoTest {

    /**
     * 在同一类加载器内启动两个容器，核对定义加载到销毁的轨迹以及静态初始化次数。
     */
    @Test
    void tracesOneSingletonFromDefinitionToDestruction() {
        LifecycleTrace firstTrace = new LifecycleTrace("普通单例");
        LifecycleDemoBean firstBean = BeanLifecycleDemo.run(firstTrace);
        LifecycleTrace secondTrace = new LifecycleTrace("重新创建容器");
        LifecycleDemoBean secondBean = BeanLifecycleDemo.run(secondTrace);

        assertThat(firstBean.getMessage()).isEqualTo(BeanLifecycleDemo.PROCESSED_MESSAGE);
        assertThat(secondBean.getMessage()).isEqualTo(firstBean.getMessage());
        assertThat(firstBean.getDependency()).isNotNull().isNotSameAs(secondBean.getDependency());
        assertThat(secondBean).isNotSameAs(firstBean);
        assertThat(firstBean.isRunning()).isFalse();
        assertThat(secondBean.isRunning()).isFalse();

        assertThat(callbacks(firstTrace.snapshot())).containsSubsequence(
                "postProcessBeforeInstantiation", "determineCandidateConstructors", "JVM.<clinit>", "constructor");
        assertThat(callbacks(secondTrace.snapshot())).doesNotContain("JVM.<clinit>");
        verifyLifecycle(firstTrace);
        verifyLifecycle(secondTrace);
    }

    /**
     * 使用默认配置档案执行组件扫描，核对带有演示档案条件的目标不会进入注册表。
     */
    @Test
    void skipsDemoComponentInDefaultProfile() {
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            context.getEnvironment().setActiveProfiles("default");
            context.scan(LifecycleDemoBean.class.getPackageName());

            assertThat(context.containsBeanDefinition(BeanLifecycleDemo.BEAN_NAME)).isFalse();
        }
    }

    /**
     * 对延迟单例做显式类型查询，只检查此次操作新增的轨迹，排除刷新时的类型探测。
     */
    @Test
    void predictsTypeWithoutInstantiatingLazyBean() {
        String target = "lazyTypeTarget";
        LifecycleTrace trace = new LifecycleTrace("延迟单例类型查询");
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            DefaultListableBeanFactory factory = context.getDefaultListableBeanFactory();
            context.registerBean(target, ConditionalTarget.class, () -> {
                trace.record(target, "constructor", "已创建延迟目标");
                return new ConditionalTarget();
            }, definition -> definition.setLazyInit(true));
            context.registerBean(TypePredictionObserver.class, () -> new TypePredictionObserver(trace, target));
            context.refresh();

            int start = trace.snapshot().size();
            assertThat(context.getType(target, false)).isEqualTo(ConditionalTarget.class);
            List<LifecycleTrace.Event> events = trace.snapshot();
            assertThat(callbacks(events.subList(start, events.size()))).contains("predictBeanType");
            assertThat(callbacks(events)).doesNotContain("constructor");
            assertThat(factory.containsSingleton(target)).isFalse();
        }
    }

    /**
     * 只在此容器允许循环引用，使用两个 setter 让第二个 Bean 回查正在创建的第一个 Bean。
     */
    @Test
    void exposesEarlyReferenceDuringSetterCycle() {
        String target = "firstCycleBean";
        String consumer = "secondCycleBean";
        LifecycleTrace trace = new LifecycleTrace("属性循环依赖");
        EarlyReferenceObserver observer = new EarlyReferenceObserver(trace, target);
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            context.getDefaultListableBeanFactory().setAllowCircularReferences(true);
            context.registerBeanDefinition(target, cycleDefinition(consumer));
            context.registerBeanDefinition(consumer, cycleDefinition(target));
            context.registerBean(EarlyReferenceObserver.class, () -> observer);
            context.refresh();

            CycleParticipant first = context.getBean(target, CycleParticipant.class);
            CycleParticipant second = context.getBean(consumer, CycleParticipant.class);
            assertThat(callbacks(trace.snapshot())).containsExactly("getEarlyBeanReference");
            assertThat(second.getPeer()).isSameAs(observer.observedReference()).isSameAs(first);
            assertThat(first.getPeer()).isSameAs(second);
        }
    }

    /**
     * 移除已经处理过的定义，确认容器确实销毁了其缓存的单例并通知处理器重置元数据。
     */
    @Test
    void resetsMergedMetadataWhenDefinitionIsRemoved() {
        String target = "definitionResetTarget";
        LifecycleTrace trace = new LifecycleTrace("定义重置");
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            context.registerBean(target, ConditionalTarget.class);
            context.registerBean(MergedDefinitionObserver.class, () -> new MergedDefinitionObserver(trace, target));
            context.refresh();

            assertThat(context.getDefaultListableBeanFactory().containsSingleton(target)).isTrue();
            context.removeBeanDefinition(target);

            assertThat(callbacks(trace.snapshot())).containsExactly(
                    "postProcessMergedBeanDefinition", "resetBeanDefinition");
            assertThat(context.containsBeanDefinition(target)).isFalse();
            assertThat(context.getDefaultListableBeanFactory().containsSingleton(target)).isFalse();
        }
    }

    /**
     * 创建通过 Bean 名引用对方的属性定义，让循环发生在实例化之后的属性填充阶段。
     */
    private static BeanDefinition cycleDefinition(String peerName) {
        return BeanDefinitionBuilder.rootBeanDefinition(CycleParticipant.class)
                .addPropertyReference("peer", peerName)
                .getBeanDefinition();
    }

    /**
     * 核对可观察的关键偏序和只应执行一次的回调，容许框架插入其他真实事件。
     */
    private static void verifyLifecycle(LifecycleTrace trace) {
        List<LifecycleTrace.Event> events = trace.snapshot();
        List<String> callbacks = callbacks(events);
        assertThat(callbacks).containsSubsequence(
                "registerAnnotatedBean", "postProcessBeanDefinitionRegistry", "postProcessBeanFactory",
                "postProcessBeforeInstantiation", "determineCandidateConstructors", "constructor",
                "postProcessMergedBeanDefinition", "postProcessAfterInstantiation", "postProcessProperties", "setMessage",
                "BeanNameAware.setBeanName", "BeanClassLoaderAware.setBeanClassLoader", "BeanFactoryAware.setBeanFactory",
                "EnvironmentAware.setEnvironment", "EmbeddedValueResolverAware.setEmbeddedValueResolver",
                "ResourceLoaderAware.setResourceLoader", "ApplicationEventPublisherAware.setApplicationEventPublisher",
                "MessageSourceAware.setMessageSource", "ApplicationContextAware.setApplicationContext",
                "postProcessBeforeInitialization", "@PostConstruct", "InitializingBean.afterPropertiesSet", "customInit",
                "postProcessAfterInitialization", "SmartInitializingSingleton.afterSingletonsInstantiated",
                "SmartLifecycle.start", "ContextRefreshedEvent", "getBean", "ContextClosedEvent",
                "SmartLifecycle.stop", "postProcessBeforeDestruction", "@PreDestroy",
                "DisposableBean.destroy", "customDestroy");
        assertThat(callbacks).containsOnlyOnce("constructor", "setMessage", "@PostConstruct",
                "InitializingBean.afterPropertiesSet", "customInit", "postProcessBeforeDestruction",
                "@PreDestroy", "DisposableBean.destroy", "customDestroy");
        assertThat(callbacks).contains("requiresDestruction");
        assertThat(events.getFirst().detail()).contains("定义类型=AnnotatedGenericBeanDefinition",
                LifecycleDemoBean.class.getName(), "作用域=singleton");
        assertThat(events).anySatisfy(event -> {
            assertThat(event.callback()).isEqualTo("postProcessBeanFactory");
            assertThat(event.detail()).contains("初始化方法=customInit", "销毁方法=customDestroy");
        }).anySatisfy(event -> {
            assertThat(event.callback()).isEqualTo("postProcessAfterInstantiation");
            assertThat(event.detail()).isEqualTo("当前 message=null");
        }).anySatisfy(event -> {
            assertThat(event.callback()).isEqualTo("postProcessBeforeInitialization");
            assertThat(event.detail()).endsWith(BeanLifecycleDemo.PROCESSED_MESSAGE);
        });

        for (int index = 0; index < events.size(); index++) {
            LifecycleTrace.Event event = events.get(index);
            assertThat(event.sequence()).isEqualTo(index + 1);
            assertThat(event.beanName()).isEqualTo(BeanLifecycleDemo.BEAN_NAME);
        }
    }

    /**
     * 提取回调名用于断言，与控制台展示的详细状态保留在同一批事件中。
     */
    private static List<String> callbacks(List<LifecycleTrace.Event> events) {
        return events.stream().map(LifecycleTrace.Event::callback).toList();
    }

    /**
     * 条件场景使用的最小单例类型，与普通生命周期目标类的静态初始化相互独立。
     */
    static final class ConditionalTarget {
    }

    /**
     * 只包含一个可写依赖属性，用于构造两个同类型单例之间的 setter 循环。
     */
    static final class CycleParticipant {

        private CycleParticipant peer;

        /**
         * 接收 Spring 解析出的另一个单例引用，其中一方得到的是提前引用。
         */
        public void setPeer(CycleParticipant peer) {
            this.peer = peer;
        }

        /**
         * 返回容器实际注入的对象，用于验证对象身份。
         */
        CycleParticipant getPeer() {
            return peer;
        }
    }
}

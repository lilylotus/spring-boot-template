package com.example.template.bean;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.springframework.beans.factory.BeanClassLoaderAware;
import org.springframework.beans.factory.BeanFactory;
import org.springframework.beans.factory.BeanFactoryAware;
import org.springframework.beans.factory.BeanNameAware;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationContextAware;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.ApplicationEventPublisherAware;
import org.springframework.context.EmbeddedValueResolverAware;
import org.springframework.context.EnvironmentAware;
import org.springframework.context.MessageSource;
import org.springframework.context.MessageSourceAware;
import org.springframework.context.ResourceLoaderAware;
import org.springframework.context.SmartLifecycle;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Component;
import org.springframework.util.StringValueResolver;

/**
 * 由注解声明的目标单例，在同一个实例上记录依赖注入、容器感知、初始化和销毁。
 * 仅当演示配置档案启用时注册，常规组件扫描时会跳过该类型。
 */
@Component(BeanLifecycleDemo.BEAN_NAME)
@Profile(BeanLifecycleDemo.DEMO_PROFILE)
final class LifecycleDemoBean implements BeanNameAware, BeanClassLoaderAware, BeanFactoryAware,
        EnvironmentAware, EmbeddedValueResolverAware, ResourceLoaderAware, ApplicationEventPublisherAware,
        MessageSourceAware, ApplicationContextAware, InitializingBean, SmartInitializingSingleton,
        SmartLifecycle, DisposableBean {

    static {
        // JVM 在首次主动使用类时执行此块。定义加载和类解析可能更早完成。
        LifecycleTrace.recordClassInitialization(BeanLifecycleDemo.BEAN_NAME);
    }

    private final LifecycleDemoDependency dependency;
    private final LifecycleTrace trace;
    private String message;
    private volatile boolean running;

    /**
     * Spring 选定 @Autowired 构造器后解析两个依赖并创建实例，此时定义中的属性尚未填充。
     */
    @Autowired
    LifecycleDemoBean(LifecycleDemoDependency dependency, LifecycleTrace trace) {
        this.dependency = dependency;
        this.trace = trace;
        record("constructor", "已收到构造器依赖，message=" + message);
    }

    /**
     * Spring 在属性填充时传入 Bean 定义中最终生效的 message。
     */
    public void setMessage(String message) {
        this.message = message;
        record("setMessage", "已注入 message=" + message);
    }

    /**
     * 读取当前属性值，供观察器区分属性填充前后的状态。
     */
    String getMessage() {
        return message;
    }

    /**
     * 返回构造器接收到的依赖，供测试核对容器注入的对象身份。
     */
    LifecycleDemoDependency getDependency() {
        return dependency;
    }

    /**
     * BeanFactory 在初始化前直接提供注册时使用的 Bean 名称。
     */
    @Override
    public void setBeanName(String name) {
        record("BeanNameAware.setBeanName", "容器分配的名称=" + name);
    }

    /**
     * BeanFactory 在初始化前提供用于解析 Bean 类型的类加载器。
     */
    @Override
    public void setBeanClassLoader(ClassLoader classLoader) {
        record("BeanClassLoaderAware.setBeanClassLoader", "类加载器类型=" + classLoader.getClass().getSimpleName());
    }

    /**
     * BeanFactory 在基本感知回调中提供持有当前 Bean 的工厂。
     */
    @Override
    public void setBeanFactory(BeanFactory beanFactory) {
        record("BeanFactoryAware.setBeanFactory", "工厂类型=" + beanFactory.getClass().getSimpleName());
    }

    /**
     * 应用上下文通过其感知处理器提供环境，可在此读取属性和配置档案。
     */
    @Override
    public void setEnvironment(Environment environment) {
        record("EnvironmentAware.setEnvironment", "环境类型=" + environment.getClass().getSimpleName());
    }

    /**
     * 上下文在初始化前提供字符串解析器，可解析配置中的占位符等嵌入值。
     */
    @Override
    public void setEmbeddedValueResolver(StringValueResolver resolver) {
        record("EmbeddedValueResolverAware.setEmbeddedValueResolver", "解析器类型=" + resolver.getClass().getSimpleName());
    }

    /**
     * 上下文在初始化前提供资源加载器，可按路径取得类路径或文件资源。
     */
    @Override
    public void setResourceLoader(ResourceLoader resourceLoader) {
        record("ResourceLoaderAware.setResourceLoader", "资源加载器类型=" + resourceLoader.getClass().getSimpleName());
    }

    /**
     * 上下文在初始化前提供事件发布器，Bean 随后可通过它发布应用事件。
     */
    @Override
    public void setApplicationEventPublisher(ApplicationEventPublisher publisher) {
        record("ApplicationEventPublisherAware.setApplicationEventPublisher", "事件发布器类型=" + publisher.getClass().getSimpleName());
    }

    /**
     * 上下文在初始化前提供消息源，可按消息键和地区解析文本。
     */
    @Override
    public void setMessageSource(MessageSource messageSource) {
        record("MessageSourceAware.setMessageSource", "消息源类型=" + messageSource.getClass().getSimpleName());
    }

    /**
     * 上下文感知处理器在相关感知回调之后交付完整的应用上下文。
     */
    @Override
    public void setApplicationContext(ApplicationContext context) {
        record("ApplicationContextAware.setApplicationContext", "上下文类型=" + context.getClass().getSimpleName());
    }

    /**
     * 注解后处理器在初始化前处理链中调用。构造器依赖、普通属性和感知回调均已就绪。
     */
    @PostConstruct
    void postConstruct() {
        record("@PostConstruct", "可读取已注入的 message=" + message);
    }

    /**
     * Spring 在初始化前处理器执行完成后调用 InitializingBean 接口方法。
     */
    @Override
    public void afterPropertiesSet() {
        record("InitializingBean.afterPropertiesSet", "接口初始化回调");
    }

    /**
     * Spring 在 afterPropertiesSet 之后调用工厂后处理器登记的自定义初始化方法。
     */
    public void customInit() {
        record("customInit", "Bean 定义指定的初始化回调");
    }

    /**
     * BeanFactory 在常规非延迟单例完成实例化后调用，此时可使用其他已创建的单例。
     */
    @Override
    public void afterSingletonsInstantiated() {
        record("SmartInitializingSingleton.afterSingletonsInstantiated", "常规非延迟单例已创建");
    }

    /**
     * 容器刷新尾声由生命周期处理器自动启动，先更新运行状态再记录事件。
     */
    @Override
    public void start() {
        running = true;
        record("SmartLifecycle.start", "组件已进入运行状态");
    }

    /**
     * 容器关闭期间由生命周期处理器触发，先停止运行，再进入单例销毁阶段。
     * SmartLifecycle 的默认带回调 stop 方法委托给本方法，随后通知容器停止已完成。
     */
    @Override
    public void stop() {
        running = false;
        record("SmartLifecycle.stop", "组件已停止运行");
    }

    /**
     * 向生命周期处理器提供运行状态，容器据此决定是否执行启动或停止。
     */
    @Override
    public boolean isRunning() {
        return running;
    }

    /**
     * 注解后处理器在销毁前处理链中调用。这里可以访问仍持有的依赖以释放资源。
     */
    @PreDestroy
    void preDestroy() {
        record("@PreDestroy", "注解销毁回调");
    }

    /**
     * Spring 在销毁前处理链执行完毕后调用 DisposableBean 接口方法。
     */
    @Override
    public void destroy() {
        record("DisposableBean.destroy", "接口销毁回调");
    }

    /**
     * Spring 在 DisposableBean.destroy 之后调用工厂后处理器登记的自定义销毁方法。
     */
    public void customDestroy() {
        record("customDestroy", "Bean 定义指定的销毁回调");
    }

    /**
     * 将目标 Bean 的回调和当时的状态记到当前容器的轨迹中。
     */
    private void record(String callback, String detail) {
        trace.record(BeanLifecycleDemo.BEAN_NAME, callback, detail);
    }
}

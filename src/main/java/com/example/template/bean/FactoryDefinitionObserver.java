package com.example.template.bean;

import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;

/**
 * 在目标实例化前为注解定义补充属性与自定义生命周期回调的元数据。
 */
final class FactoryDefinitionObserver implements BeanFactoryPostProcessor {

    private final LifecycleTrace trace;

    /**
     * 接收当前容器的事件记录器。
     */
    FactoryDefinitionObserver(LifecycleTrace trace) {
        this.trace = trace;
    }

    /**
     * 注册表处理结束后由 Spring 调用。此时目标尚未实例化，属性值保存在定义中，
     * 稍后由容器传给 setter。两个方法名供容器在初始化和销毁对应阶段调用。
     */
    @Override
    public void postProcessBeanFactory(ConfigurableListableBeanFactory beanFactory) {
        BeanDefinition definition = beanFactory.getBeanDefinition(BeanLifecycleDemo.BEAN_NAME);
        definition.getPropertyValues().add("message", BeanLifecycleDemo.PROCESSED_MESSAGE);
        definition.setInitMethodName("customInit");
        definition.setDestroyMethodName("customDestroy");
        trace.record(BeanLifecycleDemo.BEAN_NAME, "postProcessBeanFactory",
                "message=" + BeanLifecycleDemo.PROCESSED_MESSAGE
                        + "，初始化方法=" + definition.getInitMethodName()
                        + "，销毁方法=" + definition.getDestroyMethodName());
    }
}

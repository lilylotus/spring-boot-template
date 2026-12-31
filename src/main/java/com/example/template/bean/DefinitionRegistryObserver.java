package com.example.template.bean;

import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.support.BeanDefinitionRegistry;
import org.springframework.beans.factory.support.BeanDefinitionRegistryPostProcessor;

/**
 * 在注册表后处理阶段观察已加载的 Bean 定义。
 */
final class DefinitionRegistryObserver implements BeanDefinitionRegistryPostProcessor {

    private final LifecycleTrace trace;

    /**
     * 使用当前容器的记录器，以便与后续实例回调共用序号。
     */
    DefinitionRegistryObserver(LifecycleTrace trace) {
        this.trace = trace;
    }

    /**
     * Spring 在普通工厂后处理器之前调用此方法。此时可注册或修改定义，
     * 本观察器只读取目标定义中的类名，不触发实例创建。
     */
    @Override
    public void postProcessBeanDefinitionRegistry(BeanDefinitionRegistry registry) {
        BeanDefinition definition = registry.getBeanDefinition(BeanLifecycleDemo.BEAN_NAME);
        trace.record(BeanLifecycleDemo.BEAN_NAME, "postProcessBeanDefinitionRegistry",
                "定义已注册，类名=" + definition.getBeanClassName());
    }
}

package com.example.template.bean;

import org.springframework.beans.factory.support.MergedBeanDefinitionPostProcessor;
import org.springframework.beans.factory.support.RootBeanDefinition;

/**
 * 观察合并定义的后处理及定义重置通知，可在各场景中指定目标 Bean。
 */
final class MergedDefinitionObserver implements MergedBeanDefinitionPostProcessor {

    private final LifecycleTrace trace;
    private final String targetBeanName;

    /**
     * 将合并与重置事件限定在当前场景指定的目标定义。
     */
    MergedDefinitionObserver(LifecycleTrace trace, String targetBeanName) {
        this.trace = trace;
        this.targetBeanName = targetBeanName;
    }

    /**
     * 在普通创建路径中，Spring 已调用构造器，但尚未填充实例属性。
     * 此处读取合并定义和解析后的类型，演示可在此阶段检查注入元数据。
     */
    @Override
    public void postProcessMergedBeanDefinition(RootBeanDefinition definition, Class<?> beanType, String beanName) {
        if (targetBeanName.equals(beanName)) {
            trace.record(beanName, "postProcessMergedBeanDefinition", "合并定义类型=" + beanType.getSimpleName());
        }
    }

    /**
     * 当目标定义被移除或替换时，Spring 通知处理器清理按 Bean 名缓存的元数据。
     * 本处理器不持有元数据缓存，只记录收到的通知。
     */
    @Override
    public void resetBeanDefinition(String beanName) {
        if (targetBeanName.equals(beanName)) {
            trace.record(beanName, "resetBeanDefinition", "原定义已重置，处理器可清理缓存");
        }
    }
}

package com.example.template.bean;

import org.springframework.beans.factory.config.InstantiationAwareBeanPostProcessor;
import org.springframework.lang.Nullable;

/**
 * 观察 Spring 在实例化前是否有机会替换目标 Bean。
 */
final class BeforeInstantiationObserver implements InstantiationAwareBeanPostProcessor {

    private final LifecycleTrace trace;

    /**
     * 接收当前演示容器的记录器。
     */
    BeforeInstantiationObserver(LifecycleTrace trace) {
        this.trace = trace;
    }

    /**
     * Spring 在解析出目标类型后调用。此时还没有原始实例，返回 null 让容器继续构造。
     * 若返回非空对象，容器会跳过常规实例化、注入及初始化，只对替代对象做初始化后处理。
     */
    @Override
    public @Nullable Object postProcessBeforeInstantiation(Class<?> beanClass, String beanName) {
        if (BeanLifecycleDemo.BEAN_NAME.equals(beanName)) {
            trace.record(beanName, "postProcessBeforeInstantiation", "已解析类型=" + beanClass.getSimpleName());
        }
        return null;
    }
}

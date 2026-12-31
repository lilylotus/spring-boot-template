package com.example.template.bean;

import org.springframework.beans.factory.config.BeanPostProcessor;

/**
 * 观察目标 Bean 完成所有常规初始化回调之后的处理。
 */
final class AfterInitializationObserver implements BeanPostProcessor {

    private final LifecycleTrace trace;

    /**
     * 接收当前演示容器的记录器。
     */
    AfterInitializationObserver(LifecycleTrace trace) {
        this.trace = trace;
    }

    /**
     * Spring 执行完目标的初始化方法后调用。此处返回原实例供后续处理器和使用方使用，
     * 这个阶段也是处理器可用代理包装实例的时机。
     */
    @Override
    public Object postProcessAfterInitialization(Object bean, String beanName) {
        if (BeanLifecycleDemo.BEAN_NAME.equals(beanName)) {
            trace.record(beanName, "postProcessAfterInitialization", "初始化回调已执行");
        }
        return bean;
    }
}

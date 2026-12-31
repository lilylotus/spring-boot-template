package com.example.template.bean;

import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.core.PriorityOrdered;

/**
 * 观察属性填充和基本感知回调结束之后的初始化前处理。
 */
final class BeforeInitializationObserver implements BeanPostProcessor, PriorityOrdered {

    private final LifecycleTrace trace;

    /**
     * 接收当前演示容器的记录器。
     */
    BeforeInitializationObserver(LifecycleTrace trace) {
        this.trace = trace;
    }

    /**
     * Spring 在初始化前处理链中调用。此时可查看已注入的属性，返回原实例让后续处理器
     * 继续执行，包括调用 @PostConstruct 的注解处理器。
     */
    @Override
    public Object postProcessBeforeInitialization(Object bean, String beanName) {
        if (BeanLifecycleDemo.BEAN_NAME.equals(beanName)) {
            trace.record(beanName, "postProcessBeforeInitialization",
                    "当前 message=" + ((LifecycleDemoBean) bean).getMessage());
        }
        return bean;
    }

    /**
     * 使该观察点出现在处理 @PostConstruct 的注解处理器之前。
     */
    @Override
    public int getOrder() {
        return HIGHEST_PRECEDENCE;
    }
}

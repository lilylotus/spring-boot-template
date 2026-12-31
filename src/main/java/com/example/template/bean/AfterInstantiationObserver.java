package com.example.template.bean;

import org.springframework.beans.factory.config.InstantiationAwareBeanPostProcessor;

/**
 * 观察实例已创建、属性尚未填充的时刻。
 */
final class AfterInstantiationObserver implements InstantiationAwareBeanPostProcessor {

    private final LifecycleTrace trace;

    /**
     * 接收当前演示容器的记录器。
     */
    AfterInstantiationObserver(LifecycleTrace trace) {
        this.trace = trace;
    }

    /**
     * Spring 在实例化及合并定义后处理结束后调用。此时构造器依赖已注入，
     * 通过 setter 设置的属性仍保留初始状态。返回 true 使 Spring 继续填充属性。
     */
    @Override
    public boolean postProcessAfterInstantiation(Object bean, String beanName) {
        if (BeanLifecycleDemo.BEAN_NAME.equals(beanName)) {
            LifecycleDemoBean target = (LifecycleDemoBean) bean;
            trace.record(beanName, "postProcessAfterInstantiation", "当前 message=" + target.getMessage());
        }
        return true;
    }
}

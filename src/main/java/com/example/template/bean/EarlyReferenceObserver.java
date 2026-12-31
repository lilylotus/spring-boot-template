package com.example.template.bean;

import org.springframework.beans.factory.config.SmartInstantiationAwareBeanPostProcessor;

/**
 * 观察 setter 循环依赖中，容器如何提前暴露正在创建的单例。
 */
final class EarlyReferenceObserver implements SmartInstantiationAwareBeanPostProcessor {

    private final LifecycleTrace trace;
    private final String targetBeanName;
    private Object observedReference;

    /**
     * 只记录指定目标的提前引用，避免把其他 Bean 的正常创建事件混入轨迹。
     */
    EarlyReferenceObserver(LifecycleTrace trace, String targetBeanName) {
        this.trace = trace;
        this.targetBeanName = targetBeanName;
    }

    /**
     * 当另一个 Bean 回查正在创建的单例并实际需要提前引用时，由 Spring 调用。
     * 此时目标属性可能尚未填充。返回原实例使注入值沿用同一个对象。
     */
    @Override
    public Object getEarlyBeanReference(Object bean, String beanName) {
        if (targetBeanName.equals(beanName)) {
            observedReference = bean;
            trace.record(beanName, "getEarlyBeanReference", "将正在创建的实例交给依赖方");
        }
        return bean;
    }

    /**
     * 返回最近一次捕获的目标引用，供测试与最终注入值比较对象身份。
     */
    Object observedReference() {
        return observedReference;
    }
}

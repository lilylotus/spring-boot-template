package com.example.template.bean;

import org.springframework.beans.PropertyValue;
import org.springframework.beans.PropertyValues;
import org.springframework.beans.factory.config.InstantiationAwareBeanPostProcessor;

/**
 * 观察属性填充之前传给后处理器的属性值。
 */
final class PropertyValuesObserver implements InstantiationAwareBeanPostProcessor {

    private final LifecycleTrace trace;

    /**
     * 接收当前演示容器的记录器。
     */
    PropertyValuesObserver(LifecycleTrace trace) {
        this.trace = trace;
    }

    /**
     * Spring 在应用定义中的属性值前调用。可替换属性集合或补充注入策略，
     * 这里返回原集合，让容器继续应用工厂后处理器写入的 message。
     */
    @Override
    public PropertyValues postProcessProperties(PropertyValues values, Object bean, String beanName) {
        if (BeanLifecycleDemo.BEAN_NAME.equals(beanName)) {
            PropertyValue message = values.getPropertyValue("message");
            trace.record(beanName, "postProcessProperties",
                    "待应用的 message=" + (message == null ? "未定义" : message.getValue()));
        }
        return values;
    }
}

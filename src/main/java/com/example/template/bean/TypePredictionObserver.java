package com.example.template.bean;

import org.springframework.beans.factory.config.SmartInstantiationAwareBeanPostProcessor;
import org.springframework.lang.Nullable;

/**
 * 观察尚未实例化的目标 Bean 在类型匹配期间触发的处理器回调。
 */
final class TypePredictionObserver implements SmartInstantiationAwareBeanPostProcessor {

    private final LifecycleTrace trace;
    private final String targetBeanName;

    /**
     * 接收类型查询场景的记录器和延迟初始化目标名。
     */
    TypePredictionObserver(LifecycleTrace trace, String targetBeanName) {
        this.trace = trace;
        this.targetBeanName = targetBeanName;
    }

    /**
     * BeanFactory 在类型匹配且目标尚未实例化时可能调用。返回 null 表示不提供替代预测，
     * 容器可继续询问其他处理器或使用定义推断出的类型，查询不需要创建目标。
     */
    @Override
    public @Nullable Class<?> predictBeanType(Class<?> beanClass, String beanName) {
        if (targetBeanName.equals(beanName)) {
            trace.record(beanName, "predictBeanType", "候选类型=" + beanClass.getSimpleName());
        }
        return null;
    }

    /**
     * 当容器请求确定最终暴露类型时记录该调用。返回原类型，表示本处理器不会替换实例类型。
     * 普通类型查询可只触发预测回调，是否调用此方法取决于容器的代码路径。
     */
    @Override
    public Class<?> determineBeanType(Class<?> beanClass, String beanName) {
        if (targetBeanName.equals(beanName)) {
            trace.record(beanName, "determineBeanType", "暴露类型=" + beanClass.getSimpleName());
        }
        return beanClass;
    }
}

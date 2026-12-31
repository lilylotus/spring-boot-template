package com.example.template.bean;

import java.lang.reflect.Constructor;

import org.springframework.beans.factory.config.SmartInstantiationAwareBeanPostProcessor;
import org.springframework.core.PriorityOrdered;
import org.springframework.lang.Nullable;

/**
 * 观察 Spring 请求处理器提供候选构造器的时机。
 */
final class CandidateConstructorsObserver implements SmartInstantiationAwareBeanPostProcessor, PriorityOrdered {

    private final LifecycleTrace trace;

    /**
     * 接收当前演示容器的记录器。
     */
    CandidateConstructorsObserver(LifecycleTrace trace) {
        this.trace = trace;
    }

    /**
     * Spring 在创建原始实例前询问候选构造器。此处返回 null 表示不提供候选，
     * 后续的注解处理器可根据 @Autowired 返回真正用于依赖注入的构造器。
     */
    @Override
    public @Nullable Constructor<?>[] determineCandidateConstructors(Class<?> beanClass, String beanName) {
        if (BeanLifecycleDemo.BEAN_NAME.equals(beanName)) {
            trace.record(beanName, "determineCandidateConstructors", "允许后续处理器选择构造器");
        }
        return null;
    }

    /**
     * 先于注解处理器观察选择请求，否则其返回候选后，容器无需再查询后续处理器。
     */
    @Override
    public int getOrder() {
        return HIGHEST_PRECEDENCE;
    }
}

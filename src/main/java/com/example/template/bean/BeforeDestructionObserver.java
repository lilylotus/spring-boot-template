package com.example.template.bean;

import org.springframework.beans.factory.config.DestructionAwareBeanPostProcessor;
import org.springframework.core.PriorityOrdered;

/**
 * 在 Spring 销毁适配器进入目标 Bean 的销毁回调前记录事件。
 */
final class BeforeDestructionObserver implements DestructionAwareBeanPostProcessor, PriorityOrdered {

    private final LifecycleTrace trace;

    /**
     * 接收记录器，使销毁事件接续启动阶段的序号。
     */
    BeforeDestructionObserver(LifecycleTrace trace) {
        this.trace = trace;
    }

    /**
     * Spring 在判断实例是否需要销毁处理时调用。此处仅匹配普通场景中的目标类型，
     * 返回 false 的实例无需经过本处理器。容器可能多次进行此项判断。
     */
    @Override
    public boolean requiresDestruction(Object bean) {
        boolean target = bean instanceof LifecycleDemoBean;
        if (target) {
            trace.record(BeanLifecycleDemo.BEAN_NAME, "requiresDestruction", "目标需要销毁前处理");
        }
        return target;
    }

    /**
     * 容器显式关闭并开始销毁已注册的目标单例时调用，随后还有其他销毁处理器和目标方法。
     */
    @Override
    public void postProcessBeforeDestruction(Object bean, String beanName) {
        trace.record(beanName, "postProcessBeforeDestruction", "目标仍可访问，开始销毁前处理");
    }

    /**
     * 使销毁前观察点先于处理 @PreDestroy 的注解处理器。
     */
    @Override
    public int getOrder() {
        return HIGHEST_PRECEDENCE;
    }
}

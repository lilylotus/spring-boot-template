package com.example.template.bean;

import org.springframework.context.ApplicationListener;
import org.springframework.context.event.ContextClosedEvent;

/**
 * 观察独立容器开始关闭时发布的事件。
 */
final class ClosedEventObserver implements ApplicationListener<ContextClosedEvent> {

    private final LifecycleTrace trace;

    /**
     * 接收与目标 Bean 共用的记录器。
     */
    ClosedEventObserver(LifecycleTrace trace) {
        this.trace = trace;
    }

    /**
     * 正常关闭容器时，Spring 先发布关闭事件，然后停止生命周期组件并销毁单例。
     */
    @Override
    public void onApplicationEvent(ContextClosedEvent event) {
        trace.record(BeanLifecycleDemo.BEAN_NAME, "ContextClosedEvent", "上下文开始关闭");
    }
}

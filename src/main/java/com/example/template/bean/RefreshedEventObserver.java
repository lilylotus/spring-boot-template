package com.example.template.bean;

import org.springframework.context.ApplicationListener;
import org.springframework.context.event.ContextRefreshedEvent;

/**
 * 观察独立容器完成刷新时发布的上下文事件。
 */
final class RefreshedEventObserver implements ApplicationListener<ContextRefreshedEvent> {

    private final LifecycleTrace trace;

    /**
     * 接收与目标 Bean 共用的记录器。
     */
    RefreshedEventObserver(LifecycleTrace trace) {
        this.trace = trace;
    }

    /**
     * Spring 在自动启动生命周期组件后发布此事件，表示当前容器刷新流程结束。
     */
    @Override
    public void onApplicationEvent(ContextRefreshedEvent event) {
        trace.record(BeanLifecycleDemo.BEAN_NAME, "ContextRefreshedEvent", "上下文已完成刷新");
    }
}

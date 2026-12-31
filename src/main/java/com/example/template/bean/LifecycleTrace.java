package com.example.template.bean;

import java.util.ArrayList;
import java.util.List;

/**
 * 保存单次演示的真实回调，并将同一批事件按发生顺序输出到测试控制台。
 */
final class LifecycleTrace {

    private static final ThreadLocal<LifecycleTrace> REFRESH_TRACE = new ThreadLocal<>();

    private final String scenario;
    private final List<Event> events = new ArrayList<>();

    /**
     * 为指定场景创建独立轨迹，序号从第一条事件开始计数。
     */
    LifecycleTrace(String scenario) {
        this.scenario = scenario;
    }

    /**
     * 在刷新期间向静态初始化块提供当前轨迹。容器在调用线程中同步创建演示单例。
     */
    void duringRefresh(Runnable refresh) {
        REFRESH_TRACE.set(this);
        try {
            refresh.run();
        } finally {
            // 即使刷新失败也要释放绑定，后续场景会使用自己的记录器。
            REFRESH_TRACE.remove();
        }
    }

    /**
     * 由 JVM 首次执行目标类的静态初始化块时调用，此时实例的构造参数尚不可用。
     */
    static void recordClassInitialization(String beanName) {
        LifecycleTrace trace = REFRESH_TRACE.get();
        if (trace != null) {
            trace.record(beanName, "JVM.<clinit>", "首次执行目标类的静态初始化块");
        }
    }

    /**
     * 记录目标 Bean、操作和当时可观察的状态，同步输出保证日志顺序与断言一致。
     */
    synchronized void record(String beanName, String callback, String detail) {
        Event event = new Event(events.size() + 1, beanName, callback, detail);
        events.add(event);
        System.out.printf("[%s %02d] %s %s | %s%n",
                scenario, event.sequence(), event.beanName(), event.callback(), event.detail());
    }

    /**
     * 返回当前事件的不可变快照，调用方可比较显式操作前后新增的事件。
     */
    synchronized List<Event> snapshot() {
        return List.copyOf(events);
    }

    /**
     * 一次观察的序号、目标 Bean、回调名称和当时的状态。
     */
    record Event(int sequence, String beanName, String callback, String detail) {
    }
}

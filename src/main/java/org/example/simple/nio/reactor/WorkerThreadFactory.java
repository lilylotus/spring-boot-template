package org.example.simple.nio.reactor;

import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 两种服务共用编号生成器。即使同一服务启动多个实例，也能从线程转储定位所属池。
 */
public final class WorkerThreadFactory implements ThreadFactory {
    private static final AtomicInteger POOLS = new AtomicInteger();
    private final AtomicInteger workers = new AtomicInteger();
    private final String prefix;

    /**
     * 为新工作池分配唯一编号，并记录创建者的完整类名。
     *
     * @param owner 实际创建工作池的服务端类
     */
    public WorkerThreadFactory(Class<?> owner) {
        prefix = owner.getName() + "-pool-" + POOLS.incrementAndGet() + "-worker-";
    }

    /**
     * 创建带有服务端类名、池编号和池内序号的非守护平台线程。
     *
     * @param task 由线程池交给新线程执行的任务
     * @return 尚未启动的工作线程
     */
    @Override
    public Thread newThread(Runnable task) {
        return Thread.ofPlatform().name(prefix + workers.incrementAndGet()).daemon(false).unstarted(task);
    }
}

package org.example.simple.nio.reactor;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * 统一配置单 Reactor 和主从 Reactor 使用的工作线程池。
 * 每次调用都创建独立的池，服务端实例之间不会共享任务队列或关闭状态。
 */
public final class ReactorExecutors {
    private static final int WORKER_COUNT = 2;
    private static final int QUEUE_CAPACITY = 256;

    private ReactorExecutors() {
    }

    /**
     * 为调用方创建有界工作池。调用方在启动失败或服务停止时负责关闭该池。
     *
     * @param owner 发起创建的服务端类，其完整类名将作为工作线程的名称前缀
     * @return 仅供当前服务端实例使用的工作池
     */
    public static ThreadPoolExecutor createWorkerPool(Class<?> owner) {
        // 两个核心线程并行处理短任务，最大线程数与核心数相同，无需额外线程保活。
        // 256 个待处理的 8 KiB 数据块最多占用约 2 MiB 输入空间。
        // 队列满时立即拒绝，由 Reactor 关闭对应连接，避免事件线程代跑任务。
        return new ThreadPoolExecutor(WORKER_COUNT, WORKER_COUNT, 0L, TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(QUEUE_CAPACITY), new WorkerThreadFactory(owner),
                new ThreadPoolExecutor.AbortPolicy());
    }
}

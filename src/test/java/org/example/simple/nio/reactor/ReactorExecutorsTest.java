package org.example.simple.nio.reactor;

import org.junit.jupiter.api.Test;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 验证两种多线程 Reactor 共用的工作池配置及生命周期。
 */
class ReactorExecutorsTest {
    // 同一创建者连续申请两个池，关闭其中一个后，另一个仍应独立执行任务。
    @Test
    void createsIndependentBoundedPoolsForSameOwner() throws Exception {
        Class<?> owner = ReactorExecutorsTest.class;
        try (var first = ReactorExecutors.createWorkerPool(owner);
             var second = ReactorExecutors.createWorkerPool(owner)) {
            assertEquals(2, first.getCorePoolSize());
            assertEquals(2, first.getMaximumPoolSize());
            assertInstanceOf(ArrayBlockingQueue.class, first.getQueue());
            assertEquals(256, first.getQueue().remainingCapacity());
            assertInstanceOf(ThreadPoolExecutor.AbortPolicy.class, first.getRejectedExecutionHandler());
            assertNotSame(first.getQueue(), second.getQueue());

            String name = first.submit(() -> Thread.currentThread().getName()).get(3, TimeUnit.SECONDS);
            first.close();
            assertTrue(first.isTerminated());
            String other = second.submit(() -> Thread.currentThread().getName()).get(3, TimeUnit.SECONDS);
            assertTrue(name.startsWith(owner.getName() + "-pool-"));
            assertTrue(other.startsWith(owner.getName() + "-pool-"));
            assertNotEquals(name, other);
        }
    }
}

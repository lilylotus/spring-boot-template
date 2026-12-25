package org.example.simple.design.creational;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import java.util.stream.Stream;

import org.example.simple.design.creational.SingletonPattern.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/** 验证每种单例在重复获取和并发访问时均返回自身的同一实例。 */
class SingletonPatternTest {
    // 只传递获取动作，避免准备参数时提前初始化被测实例。
    static Stream<Arguments> implementations() {
        return Stream.of(
                Arguments.of("饿汉式（静态常量）", (Supplier<PageConfig>) EagerConfig::instance),
                Arguments.of("懒汉式（同步方法）", (Supplier<PageConfig>) SynchronizedConfig::instance),
                Arguments.of("双重检查锁（DCL）", (Supplier<PageConfig>) DoubleCheckedConfig::instance),
                Arguments.of("静态持有类", (Supplier<PageConfig>) Config::instance),
                Arguments.of("枚举单例", (Supplier<PageConfig>) () -> EnumConfig.INSTANCE));
    }

    // 名称用于区分测试报告中的实现；通过相同的获取入口比较所有线程的返回值。
    @ParameterizedTest(name = "{0}")
    @MethodSource("implementations")
    void sharesOneConfigurationAcrossThreads(String name, Supplier<PageConfig> source) throws Exception {
        int callers = 16;
        var ready = new CountDownLatch(callers);
        var start = new CountDownLatch(1);
        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            var results = new ArrayList<Future<PageConfig>>();
            try {
                for (int i = 0; i < callers; i++) {
                    results.add(pool.submit(() -> {
                        ready.countDown();
                        start.await();
                        return source.get();
                    }));
                }
                assertTrue(ready.await(5, TimeUnit.SECONDS), name + "的调用线程未及时就绪");
            } finally {
                // 即使等待超时也要放行已就绪的任务，避免关闭执行器时一直等待。
                start.countDown();
            }

            // 从并发任务中取得基准引用，主线程不抢先执行第一次初始化。
            PageConfig first = results.getFirst().get(5, TimeUnit.SECONDS);
            for (var result : results) {
                PageConfig current = result.get(5, TimeUnit.SECONDS);
                assertSame(first, current, name);
                assertEquals(20, current.pageSize(), name);
            }
            assertSame(first, source.get(), name + "在并发访问结束后仍应复用原实例");
        }
    }
}

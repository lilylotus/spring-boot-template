package org.example.simple.design.structural;

import static org.junit.jupiter.api.Assertions.*;

import java.util.concurrent.atomic.AtomicInteger;

import org.example.simple.design.structural.ProxyPattern.*;
import org.junit.jupiter.api.Test;

/** 验证代理模式的对象协作。 */
class ProxyPatternTest {
    // 读取名称不加载，重复显示只加载一次。
    @Test
    void loadsOnlyOnFirstDisplay() {
        AtomicInteger loads = new AtomicInteger();
        Image image = new ImageProxy("图", file -> {
            loads.incrementAndGet();
            return new RealImage(file);
        });
        assertEquals("图", image.name());
        assertEquals(0, loads.get());
        assertEquals("显示图片：图", image.display());
        assertEquals("显示图片：图", image.display());
        assertEquals(1, loads.get());
    }
}

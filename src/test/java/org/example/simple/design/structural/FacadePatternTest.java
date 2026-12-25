package org.example.simple.design.structural;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;

import org.example.simple.design.structural.FacadePattern.*;
import org.junit.jupiter.api.Test;

/** 验证外观模式的对象协作。 */
class FacadePatternTest {
    // 播放与关机按约定顺序调用子系统。
    @Test
    void ordersSubsystemCalls() {
        Cinema cinema = new Cinema();
        assertEquals(List.of("启动投影", "启动音响", "启动播放器"), cinema.play());
        assertEquals(List.of("关闭播放器", "关闭音响", "关闭投影"), cinema.shutdown());
    }
}

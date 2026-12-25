package org.example.simple.design.structural;

import static org.junit.jupiter.api.Assertions.*;

import org.example.simple.design.structural.AdapterPattern.*;
import org.junit.jupiter.api.Test;

/** 验证适配器模式的对象协作。 */
class AdapterPatternTest {
    // 32°F 与 212°F 分别转换为 0°C 与 100°C。
    @Test
    void convertsFreezingAndBoilingPoints() {
        assertEquals(0.0, new Adapter(new LegacySensor(32)).celsius(), 1e-9);
        assertEquals(100.0, new Adapter(new LegacySensor(212)).celsius(), 1e-9);
        assertEquals(-40.0, new Adapter(new LegacySensor(-40)).celsius(), 1e-9);
    }
}

package org.example.simple.design.behavioral;

import static org.junit.jupiter.api.Assertions.*;

import org.example.simple.design.behavioral.StrategyPattern.*;
import org.junit.jupiter.api.Test;

/** 验证策略模式的对象协作。 */
class StrategyPatternTest {
    // 同一订单切换计费策略后获得对应费用。
    @Test
    void changesAlgorithmWithoutChangingOrder() {
        Checkout order = new Checkout(1001, new FlatRate());
        assertEquals(500, order.quote());
        order.select(new ByWeight());
        assertEquals(600, order.quote());
        assertEquals(300, new Checkout(1000, new ByWeight()).quote());
        assertThrows(IllegalArgumentException.class, () -> new Checkout(0, new FlatRate()));
    }
}

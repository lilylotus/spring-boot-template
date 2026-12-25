package org.example.simple.design.behavioral;

import static org.junit.jupiter.api.Assertions.*;

import org.example.simple.design.behavioral.StatePattern.*;
import org.junit.jupiter.api.Test;

/** 验证状态模式的对象协作。 */
class StatePatternTest {
    // 合法操作推进状态，非法操作被拒绝且状态不变。
    @Test
    void guardsTransitionsAndTerminalStates() {
        Order order = new Order();
        assertThrows(IllegalStateException.class, order::ship);
        assertEquals("待支付", order.status());
        order.pay();
        assertThrows(IllegalStateException.class, order::pay);
        assertEquals("已支付", order.status());
        order.ship();
        assertThrows(IllegalStateException.class, order::cancel);
        assertEquals("已发货", order.status());
        Order cancelled = new Order();
        cancelled.cancel();
        assertThrows(IllegalStateException.class, cancelled::pay);
        assertEquals("已取消", cancelled.status());
        Order paid = new Order();
        paid.pay();
        paid.cancel();
        assertEquals("已取消", paid.status());
    }
}

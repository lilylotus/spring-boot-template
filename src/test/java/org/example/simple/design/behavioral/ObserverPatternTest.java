package org.example.simple.design.behavioral;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;

import org.example.simple.design.behavioral.ObserverPattern.*;
import org.junit.jupiter.api.Test;

/** 验证观察者模式的对象协作。 */
class ObserverPatternTest {
    // 取消订阅后停止接收通知，其他订阅者仍可收到。
    @Test
    void notifiesOnlyCurrentSubscribers() {
        Inventory stock = new Inventory();
        List<Integer> first = new ArrayList<>();
        List<Integer> second = new ArrayList<>();
        Observer reader = first::add;
        stock.subscribe(reader);
        stock.subscribe(reader);
        stock.subscribe(second::add);
        stock.update(2);
        stock.update(2);
        stock.unsubscribe(reader);
        stock.update(3);
        assertEquals(List.of(2), first);
        assertEquals(List.of(2, 3), second);
    }
}

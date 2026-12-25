package org.example.simple.design.behavioral;

import static org.junit.jupiter.api.Assertions.*;

import java.util.NoSuchElementException;

import org.example.simple.design.behavioral.IteratorPattern.*;
import org.junit.jupiter.api.Test;

/** 验证迭代器模式的对象协作。 */
class IteratorPatternTest {
    // 两次遍历互不影响，耗尽后按约定抛出异常。
    @Test
    void keepsCursorsIndependent() {
        Shelf shelf = new Shelf("甲", "乙");
        var left = shelf.iterator();
        var right = shelf.iterator();
        assertEquals("甲", left.next());
        assertEquals("乙", left.next());
        assertEquals("甲", right.next());
        assertFalse(left.hasNext());
        assertThrows(NoSuchElementException.class, left::next);
        assertFalse(new Shelf().iterator().hasNext());
    }
}

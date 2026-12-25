package org.example.simple.design.structural;

import static org.junit.jupiter.api.Assertions.*;

import org.example.simple.design.structural.CompositePattern.*;
import org.junit.jupiter.api.Test;

/** 验证组合模式的对象协作。 */
class CompositePatternTest {
    // 空目录为零，多级文件大小只累加一次。
    @Test
    void sumsNestedEntriesOnce() {
        assertEquals(0, new Directory().bytes());
        Entry nested = new Directory(new File(5), new Directory(new File(8)));
        assertEquals(15, new Directory(new File(2), nested).bytes());
        assertThrows(IllegalArgumentException.class, () -> new File(-1));
    }
}

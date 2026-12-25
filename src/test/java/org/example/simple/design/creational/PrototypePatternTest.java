package org.example.simple.design.creational;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;

import org.example.simple.design.creational.PrototypePattern.*;
import org.junit.jupiter.api.Test;

/** 验证原型模式的对象协作。 */
class PrototypePatternTest {
    // 修改副本章节不会改变原模板。
    @Test
    void isolatesEditsInBothDirections() {
        Document original = new Document(List.of("目录"));
        Document copy = original.copy();
        assertNotSame(original, copy);
        copy.append("附录");
        original.append("说明");
        assertEquals(List.of("目录", "附录"), copy.contents());
        assertEquals(List.of("目录", "说明"), original.contents());
    }
}

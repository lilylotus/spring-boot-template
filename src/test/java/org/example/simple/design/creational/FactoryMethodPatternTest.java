package org.example.simple.design.creational;

import static org.junit.jupiter.api.Assertions.*;

import org.example.simple.design.creational.FactoryMethodPattern.*;
import org.junit.jupiter.api.Test;

/** 验证工厂方法模式的对象协作。 */
class FactoryMethodPatternTest {
    // 切换创建者后生成对应的 CSV 或纯文本内容。
    @Test
    void selectsProductThroughSubclass() {
        assertEquals("\"a,b\",\"c\"\"d\"", new CsvJob().export("a,b", "c\"d"));
        assertEquals("甲 乙", new TextJob().export("甲", "乙"));
        assertThrows(IllegalArgumentException.class, () -> new TextJob().export());
    }
}

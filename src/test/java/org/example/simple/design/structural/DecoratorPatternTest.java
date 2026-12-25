package org.example.simple.design.structural;

import static org.junit.jupiter.api.Assertions.*;

import org.example.simple.design.structural.DecoratorPattern.*;
import org.junit.jupiter.api.Test;

/** 验证装饰器模式的对象协作。 */
class DecoratorPatternTest {
    // 装饰顺序改变嵌套结果，原文本对象保持不变。
    @Test
    void preservesWrappingOrder() {
        Text plain = () -> "甲";
        assertEquals("<b><i>甲</i></b>", new Bold(new Italic(plain)).render());
        assertEquals("<i><b>甲</b></i>", new Italic(new Bold(plain)).render());
        assertEquals("甲", plain.render());
    }
}

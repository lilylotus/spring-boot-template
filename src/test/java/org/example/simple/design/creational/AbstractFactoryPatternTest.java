package org.example.simple.design.creational;

import static org.junit.jupiter.api.Assertions.*;

import org.example.simple.design.creational.AbstractFactoryPattern.*;
import org.junit.jupiter.api.Test;

/** 验证抽象工厂模式的对象协作。 */
class AbstractFactoryPatternTest {
    // 两种主题下的组件分别保持风格一致。
    @Test
    void keepsWidgetFamiliesTogether() {
        assertEquals("浅色按钮 + 浅色输入框", AbstractFactoryPattern.render(new LightTheme()));
        assertEquals("深色按钮 + 深色输入框", AbstractFactoryPattern.render(new DarkTheme()));
    }
}

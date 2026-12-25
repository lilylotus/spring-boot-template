package org.example.simple.design.behavioral;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Set;

import org.example.simple.design.behavioral.InterpreterPattern.*;
import org.junit.jupiter.api.Test;

/** 验证解释器模式的对象协作。 */
class InterpreterPatternTest {
    // 嵌套规则在不同输入下分别得到真和假。
    @Test
    void evaluatesNestedRules() {
        Expression rule = new And(new Tag("甲"), new Or(new Tag("乙"), new Tag("丙")));
        assertTrue(rule.matches(Set.of("甲", "丙")));
        assertTrue(rule.matches(Set.of("甲", "乙")));
        assertFalse(rule.matches(Set.of("乙", "丙")));
        assertFalse(rule.matches(Set.of("甲")));
    }
}

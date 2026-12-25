package org.example.simple.design.behavioral;

import static org.junit.jupiter.api.Assertions.*;

import org.example.simple.design.behavioral.ChainOfResponsibilityPattern.*;
import org.junit.jupiter.api.Test;

/** 验证责任链模式的对象协作。 */
class ChainOfResponsibilityPatternTest {
    // 额度边界由首个合资格节点处理，超限请求被拒绝。
    @Test
    void stopsAtFirstQualifiedApprover() {
        Approver first = new Approver("组长", 500, new Approver("经理", 2000, null));
        assertEquals("组长", first.approve(500));
        assertEquals("经理", first.approve(501));
        assertEquals("经理", first.approve(2000));
        assertEquals("拒绝", first.approve(2001));
        assertThrows(IllegalArgumentException.class, () -> first.approve(-1));
    }
}

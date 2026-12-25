package org.example.simple.design.behavioral;

import static org.junit.jupiter.api.Assertions.*;

import org.example.simple.design.behavioral.CommandPattern.*;
import org.junit.jupiter.api.Test;

/** 验证命令模式的对象协作。 */
class CommandPatternTest {
    // 连续执行后可按逆序撤销并恢复原文。
    @Test
    void undoesInReverseOrder() {
        Editor editor = new Editor();
        History history = new History();
        history.run(new Append(editor, "甲"));
        history.run(new Append(editor, "乙"));
        assertEquals("甲乙", editor.content());
        assertTrue(history.undo());
        assertEquals("甲", editor.content());
        assertTrue(history.undo());
        assertEquals("", editor.content());
        assertFalse(history.undo());
    }
}

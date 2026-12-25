package org.example.simple.design.behavioral;

import static org.junit.jupiter.api.Assertions.*;

import org.example.simple.design.behavioral.MementoPattern.*;
import org.junit.jupiter.api.Test;

/** 验证备忘录模式的对象协作。 */
class MementoPatternTest {
    // 多次编辑后可恢复指定版本，旧快照不变。
    @Test
    void restoresAnySavedVersionRepeatedly() {
        Editor editor = new Editor();
        History history = new History();
        editor.edit("甲");
        int a = history.add(editor.save());
        editor.edit("乙");
        int b = history.add(editor.save());
        editor.edit("丙");
        editor.restore(history.get(a));
        assertEquals("甲", editor.content());
        editor.restore(history.get(b));
        assertEquals("乙", editor.content());
        editor.restore(history.get(a));
        assertEquals("甲", editor.content());
    }
}

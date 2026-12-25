package org.example.simple.design.behavioral;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;

import org.example.simple.design.behavioral.TemplateMethodPattern.*;
import org.junit.jupiter.api.Test;

/** 验证模板方法模式的对象协作。 */
class TemplateMethodPatternTest {
    // 两种输入的解析逻辑不同且执行步骤一致。
    @Test
    void fixesStepOrderForBothFormats() {
        Importer comma = new CommaImporter();
        Importer tab = new TabImporter();
        assertEquals(List.of("甲", "乙", ""), comma.process("甲,乙,"));
        assertEquals(List.of("甲", "乙"), tab.process("甲\t乙"));
        assertEquals(List.of("", "乙", ""), tab.process("\t乙\t"));
        assertEquals(List.of("读取", "解析", "保存"), comma.trace());
        assertEquals(comma.trace(), tab.trace());
        assertThrows(IllegalArgumentException.class, () -> tab.process(" "));
        assertEquals(List.of("读取"), tab.trace());
    }
}

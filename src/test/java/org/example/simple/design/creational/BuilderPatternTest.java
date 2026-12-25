package org.example.simple.design.creational;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;

import org.example.simple.design.creational.BuilderPattern.*;
import org.junit.jupiter.api.Test;

/** 验证建造者模式的对象协作。 */
class BuilderPatternTest {
    // 缺少标题时拒绝构建，后续修改不影响已建报表。
    @Test
    void freezesCompletedReport() {
        Builder builder = new Builder().section("概览");
        assertThrows(IllegalStateException.class, builder::build);
        Report first = builder.title("周报").footer("内部").build();
        builder.section("明细").footer("公开");
        assertEquals(List.of("概览"), first.sections);
        assertEquals("内部", first.footer);
        assertEquals(2, builder.build().sections.size());
    }
}

package org.example.simple.design.structural;

import static org.junit.jupiter.api.Assertions.*;

import org.example.simple.design.structural.FlyweightPattern.*;
import org.junit.jupiter.api.Test;

/** 验证享元模式的对象协作。 */
class FlyweightPatternTest {
    // 相同字形复用引用，不同坐标独立生效。
    @Test
    void sharesGlyphButNotCoordinates() {
        GlyphFactory factory = new GlyphFactory();
        Glyph glyph = factory.get('山');
        assertSame(glyph, factory.get('山'));
        assertNotSame(glyph, factory.get('水'));
        assertEquals("山位置(1,2)", glyph.draw(1, 2));
        assertEquals("山位置(4,5)", factory.get('山').draw(4, 5));
    }
}

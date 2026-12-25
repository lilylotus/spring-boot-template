package org.example.simple.design.behavioral;

import static org.junit.jupiter.api.Assertions.*;

import org.example.simple.design.behavioral.VisitorPattern.*;
import org.junit.jupiter.api.Test;

/** 验证访问者模式的对象协作。 */
class VisitorPatternTest {
    // 同一元素集合接受两个访问者，按实际元素类型分派。
    @Test
    void dispatchesOnBothShapeAndOperation() {
        Shape[] shapes = {new Circle(3), new Rectangle(4, 5)};
        Visitor area = new Area();
        Visitor perimeter = new Perimeter();
        assertEquals(9 * Math.PI, shapes[0].accept(area), 1e-9);
        assertEquals(6 * Math.PI, shapes[0].accept(perimeter), 1e-9);
        assertEquals(20, shapes[1].accept(area), 1e-9);
        assertEquals(18, shapes[1].accept(perimeter), 1e-9);
    }
}

package org.example.simple.design.behavioral;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;

import org.example.simple.design.behavioral.MediatorPattern.*;
import org.junit.jupiter.api.Test;

/** 验证中介者模式的对象协作。 */
class MediatorPatternTest {
    // 仅其他已加入的成员收到消息。
    @Test
    void routesOnlyToOtherMembers() {
        Room room = new Room();
        Member a = new Member(room, "甲");
        Member b = new Member(room, "乙");
        Member c = new Member(room, "丙");
        room.join(a);
        room.join(b);
        room.join(b);
        a.send("你好");
        assertEquals(List.of("甲：你好"), b.messages());
        assertTrue(a.messages().isEmpty());
        assertTrue(c.messages().isEmpty());
        assertThrows(IllegalStateException.class, () -> c.send("你好"));
    }
}

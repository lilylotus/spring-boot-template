package org.example.simple.design.structural;

import static org.junit.jupiter.api.Assertions.*;

import org.example.simple.design.structural.BridgePattern.*;
import org.junit.jupiter.api.Test;

/** 验证桥接模式的对象协作。 */
class BridgePatternTest {
    // 两种通知与两种渠道的四种组合均成立。
    @Test
    void combinesLevelsAndChannels() {
        assertEquals("邮件：甲", new Normal(new Email()).send("甲"));
        assertEquals("短信：甲", new Normal(new Sms()).send("甲"));
        assertEquals("邮件：【紧急】甲", new Urgent(new Email()).send("甲"));
        assertEquals("短信：【紧急】甲", new Urgent(new Sms()).send("甲"));
    }
}

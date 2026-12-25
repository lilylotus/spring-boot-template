package org.example.simple.design.structural;

/**
 * 桥接模式（结构型）。
 *
 * <p>要解决的问题：通知级别和发送渠道都在增加，为每种组合派生子类会使类数量成倍增长。
 * <p>设计目的：让普通和紧急通知独立选择邮件或短信发送器。
 * <p>角色与协作：Notification 决定消息语义，Channel 负责投递，构造时把两个变化维度连接起来。
 * <p>适用场景与取舍：适合两个维度需要独立扩展的业务。只有一个维度变化时，额外抽象会增加阅读成本。
 */
public final class BridgePattern {
    // 示例入口只负责组装各角色，无需创建外层对象。
    private BridgePattern() {
    }

    /** 实现侧只负责投递已排版的消息。 */
    interface Channel {
        // 模拟发送并返回渠道和正文。
        String deliver(String text);
    }

    /** 邮件投递实现。 */
    static final class Email implements Channel {
        /**
         * 保留通知内容并标记发送渠道。
         *
         * @param text 已按通知级别处理的正文
         * @return 标有投递渠道的模拟回执
         */
        @Override
        public String deliver(String text) {
            return "邮件：" + text;
        }
    }

    /** 短信投递实现。 */
    static final class Sms implements Channel {
        /**
         * 保留通知内容并标记发送渠道。
         *
         * @param text 已按通知级别处理的正文
         * @return 标有投递渠道的模拟回执
         */
        @Override
        public String deliver(String text) {
            return "短信：" + text;
        }
    }

    /** 抽象侧持有渠道，子类决定消息的表现形式。 */
    abstract static class Notification {
        // 可独立替换的投递实现。
        final Channel channel;

        // 建立通知与渠道的桥接关系。
        Notification(Channel channel) {
            this.channel = channel;
        }

        // 处理通知级别并返回模拟投递结果。
        abstract String send(String text);
    }

    /** 普通通知，与具体渠道无关。 */
    static final class Normal extends Notification {
        // 通过父类保存调用方选择的渠道。
        Normal(Channel channel) {
            super(channel);
        }

        /** 原样交给投递渠道。 */
        @Override
        String send(String text) {
            return channel.deliver(text);
        }
    }

    /** 紧急通知，与具体渠道无关。 */
    static final class Urgent extends Notification {
        // 通过父类保存调用方选择的渠道。
        Urgent(Channel channel) {
            super(channel);
        }

        /** 发送前加入紧急标记。 */
        @Override
        String send(String text) {
            return channel.deliver("【紧急】" + text);
        }
    }

    /**
     * 演示桥接模式，输出实际操作结果。
     *
     * @param args 命令行参数，本示例无需传参
     */
    public static void main(String[] args) {
        Notification urgent = new Urgent(new Sms());
        System.out.println(urgent.send("设备离线"));
        System.out.println(new Normal(new Email()).send("设备恢复"));
    }
}

package org.example.simple.design.behavioral;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 中介者模式（行为型）。
 *
 * <p>要解决的问题：如果每个成员维护其他人的引用，加入和离开房间时就需要同时更新多份名单。
 * <p>设计目的：聊天室负责转发成员消息。
 * <p>角色与协作：Member 只向所属 Room 发送消息。Room 统一检查成员资格并排除发送者，再转交其他成员。
 * <p>适用场景与取舍：适合协作规则集中变化的场景。房间只负责路由，消息存储仍由成员管理。
 */
public final class MediatorPattern {
    // 示例入口只负责组装各角色，无需创建外层对象。
    private MediatorPattern() {
    }

    /** 中介者维护唯一的成员名册并执行转发规则。 */
    static final class Room {
        // 按加入顺序投递，同一成员重复加入只保留一次。
        private final Set<Member> members = new LinkedHashSet<>();

        // 拒绝注册属于其他房间的成员。
        void join(Member member) {
            if (member.room != this) {
                throw new IllegalArgumentException("成员属于其他房间");
            }
            members.add(member);
        }

        // 未加入的发送者不能广播，已加入的发送者不接收自己的消息。
        private void route(Member sender, String message) {
            if (!members.contains(sender)) {
                throw new IllegalStateException("请先加入房间");
            }
            for (Member recipient : members) {
                // 使用成员身份判断，允许不同成员重名。
                if (recipient != sender) {
                    recipient.receive(sender.name + "：" + message);
                }
            }
        }
    }

    /** 同事对象，只持有中介者的引用。 */
    static final class Member {
        // 负责转发的目标房间。
        private final Room room;

        // 消息中显示的昵称。
        private final String name;

        // 当前成员收到的消息，按到达时间排列。
        private final List<String> inbox = new ArrayList<>();

        // 绑定目标房间，仍需显式加入才能发言。
        Member(Room room, String name) {
            this.room = room;
            this.name = name;
        }

        // 通过中介者转发，无需了解其他成员。
        void send(String message) {
            room.route(this, message);
        }

        // 保存已由房间标记发送者的消息。
        private void receive(String message) {
            inbox.add(message);
        }

        // 提供只读收件箱快照。
        List<String> messages() {
            return List.copyOf(inbox);
        }
    }

    /**
     * 演示中介者模式，输出实际操作结果。
     *
     * @param args 命令行参数，本示例无需传参
     */
    public static void main(String[] args) {
        Room room = new Room();
        Member sender = new Member(room, "小林");
        Member reader = new Member(room, "小李");
        room.join(sender);
        room.join(reader);
        sender.send("明天见");
        System.out.println("小李收到：" + reader.messages());
    }
}

package org.example.simple.design.behavioral;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 观察者模式（行为型）。
 *
 * <p>要解决的问题：库存服务若直接依赖每个通知接收者，每次增加提醒渠道都要修改库存更新逻辑。
 * <p>设计目的：库存变化时通知已订阅的用户。
 * <p>角色与协作：Inventory 维护订阅集合，数量变化时把新值推给 Observer，接收方自行决定如何响应。
 * <p>适用场景与取舍：适合一对多变更通知。同步回调会占用发布者线程，耗时任务应交给独立组件处理。
 */
public final class ObserverPattern {
    // 示例入口只负责组装各角色，无需创建外层对象。
    private ObserverPattern() {
    }

    /** 订阅者只依赖变更后的库存数量。 */
    interface Observer {
        // 接收非负的最新库存件数。
        void changed(int quantity);
    }

    /** 被观察对象，维护库存和当前订阅关系。 */
    static final class Inventory {
        // 同一订阅对象只接收一次通知。
        private final Set<Observer> observers = new LinkedHashSet<>();

        // 当前可用件数，初始无库存。
        private int quantity;

        // 注册观察者，不补发历史消息。
        void subscribe(Observer observer) {
            observers.add(observer);
        }

        // 移除观察者，从下一轮通知开始生效。
        void unsubscribe(Observer observer) {
            observers.remove(observer);
        }

        // 拒绝负数，仅在数量变化时同步通知当前订阅者。
        void update(int value) {
            if (value < 0) {
                throw new IllegalArgumentException("库存不能为负数");
            }
            if (quantity == value) {
                return;
            }
            quantity = value;
            // 遍历订阅快照，允许回调期间取消订阅而不破坏本轮遍历。
            for (Observer observer : List.copyOf(observers)) {
                observer.changed(value);
            }
        }
    }

    /**
     * 演示观察者模式，输出实际操作结果。
     *
     * @param args 命令行参数，本示例无需传参
     */
    public static void main(String[] args) {
        Inventory stock = new Inventory();
        Observer reader = count -> System.out.println("用户收到库存：" + count);
        stock.subscribe(reader);
        stock.subscribe(count -> System.out.println("仓库收到库存：" + count));
        stock.update(8);
        stock.unsubscribe(reader);
        stock.update(7);
    }
}

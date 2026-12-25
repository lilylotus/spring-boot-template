package org.example.simple.design.behavioral;

/**
 * 状态模式（行为型）。
 *
 * <p>要解决的问题：支付、取消和发货各自判断订单状态时，新增状态容易漏掉某个操作的限制。
 * <p>设计目的：订单由当前状态决定支付、发货和取消行为。
 * <p>角色与协作：Order 把操作交给当前 Phase，具体阶段只声明允许的迁移，默认实现拒绝其余操作。
 * <p>适用场景与取舍：适合规则随生命周期变化的对象。阶段增多后要用测试覆盖每条合法路径及终态限制。
 */
public final class StatePattern {
    // 示例入口只负责组装各角色，无需创建外层对象。
    private StatePattern() {
    }

    /** 阶段基类，默认拒绝未明确允许的动作。 */
    abstract static class Phase {
        // 返回展示给用户的阶段名称。
        abstract String label();

        // 当前阶段默认禁止支付。
        Phase pay() {
            throw new IllegalStateException(label() + "不能支付");
        }

        // 当前阶段默认禁止发货。
        Phase ship() {
            throw new IllegalStateException(label() + "不能发货");
        }

        // 当前阶段默认禁止取消。
        Phase cancel() {
            throw new IllegalStateException(label() + "不能取消");
        }
    }

    /** 待支付只开放本阶段允许的动作。 */
    static final class Pending extends Phase {
        /** 返回当前订单阶段。 */
        @Override
        String label() {
            return "待支付";
        }

        /** 支付后进入待发货阶段。 */
        @Override
        Phase pay() {
            return new Paid();
        }

        /** 发货前可取消，此示例省略资金处理。 */
        @Override
        Phase cancel() {
            return new Cancelled();
        }
    }

    /** 已支付只开放本阶段允许的动作。 */
    static final class Paid extends Phase {
        /** 返回当前订单阶段。 */
        @Override
        String label() {
            return "已支付";
        }

        /** 发货后进入已发货终态。 */
        @Override
        Phase ship() {
            return new Shipped();
        }

        /** 发货前可取消，此示例省略资金处理。 */
        @Override
        Phase cancel() {
            return new Cancelled();
        }
    }

    /** 已发货为终态，禁止继续操作。 */
    static final class Shipped extends Phase {
        /** 返回当前订单阶段。 */
        @Override
        String label() {
            return "已发货";
        }
    }

    /** 已取消为终态，禁止继续操作。 */
    static final class Cancelled extends Phase {
        /** 返回当前订单阶段。 */
        @Override
        String label() {
            return "已取消";
        }
    }

    /** 上下文只保存当前阶段，迁移规则由阶段对象提供。 */
    static final class Order {
        // 新订单从待支付开始。
        private Phase phase = new Pending();

        // 读取状态名称，不允许外部直接替换阶段。
        String status() {
            return phase.label();
        }

        // 请求支付，只有迁移成功才替换原状态。
        void pay() {
            phase = phase.pay();
        }

        // 请求发货，只有迁移成功才替换原状态。
        void ship() {
            phase = phase.ship();
        }

        // 请求取消，只有迁移成功才替换原状态。
        void cancel() {
            phase = phase.cancel();
        }
    }

    /**
     * 演示状态模式，输出实际操作结果。
     *
     * @param args 命令行参数，本示例无需传参
     */
    public static void main(String[] args) {
        Order order = new Order();
        System.out.println(order.status());
        order.pay();
        System.out.println(order.status());
        order.ship();
        System.out.println(order.status());
    }
}

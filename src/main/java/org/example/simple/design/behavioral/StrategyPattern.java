package org.example.simple.design.behavioral;

import java.util.Objects;

/**
 * 策略模式（行为型）。
 *
 * <p>要解决的问题：结算流程中直接判断所有配送方式，新增计费政策会反复修改订单代码。
 * <p>设计目的：结算时替换运费算法。
 * <p>角色与协作：Checkout 保持订单重量不变，将运费计算委托给可替换的 Shipping 策略。
 * <p>适用场景与取舍：适合运行时选择算法。调用者负责选择策略，所有实现必须遵守相同的计量单位。
 */
public final class StrategyPattern {
    // 示例入口只负责组装各角色，无需创建外层对象。
    private StrategyPattern() {
    }

    /** 运费算法共享的计量约定。 */
    interface Shipping {
        // 根据正整数克数返回运费，单位为分。
        long fee(int grams);
    }

    /** 同城配送采用统一价格。 */
    static final class FlatRate implements Shipping {
        /**
         * 不区分重量，每单收取五元。
         *
         * @param grams 订单重量，单位为克
         * @return 运费，单位为分
         */
        @Override
        public long fee(int grams) {
            return 500L;
        }
    }

    /** 快递按计费重量计价。 */
    static final class ByWeight implements Shipping {
        /**
         * 不足一千克向上取整，每千克三元。
         *
         * @param grams 订单重量，单位为克
         * @return 运费，单位为分
         */
        @Override
        public long fee(int grams) {
            // 使用长整数，避免大重量乘单价时溢出。
            return Math.ceilDiv(grams, 1000) * 300L;
        }
    }

    /** 保存订单信息和本次结算使用的算法。 */
    static final class Checkout {
        // 订单重量固定，单位为克。
        private final int grams;

        // 可在比较价格时替换的计价规则。
        private Shipping shipping;

        // 创建正重量订单并选择起始运费算法。
        Checkout(int grams, Shipping initial) {
            if (grams <= 0) {
                throw new IllegalArgumentException("订单重量必须为正数");
            }
            this.grams = grams;
            select(initial);
        }

        // 切换到非空策略，不修改订单重量。
        void select(Shipping choice) {
            shipping = Objects.requireNonNull(choice);
        }

        // 使用当前策略重新计算运费分值。
        long quote() {
            return shipping.fee(grams);
        }
    }

    /**
     * 演示策略模式，输出实际操作结果。
     *
     * @param args 命令行参数，本示例无需传参
     */
    public static void main(String[] args) {
        Checkout order = new Checkout(1500, new FlatRate());
        System.out.println("同城运费：" + order.quote() + " 分");
        order.select(new ByWeight());
        System.out.println("快递运费：" + order.quote() + " 分");
    }
}

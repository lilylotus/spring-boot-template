package org.example.simple.design.behavioral;

import java.util.Set;

/**
 * 解释器模式（行为型）。
 *
 * <p>要解决的问题：筛选条件由标签与逻辑运算任意组合，为每种组合硬编码判断会产生大量重复逻辑。
 * <p>设计目的：用终结符和与、或表达式组合筛选条件。
 * <p>角色与协作：Tag 表示终结符，And 和 Or 递归解释左右子表达式。标签集合是本次求值的上下文。
 * <p>适用场景与取舍：适合语法有限的小规则。这里直接构造语法树，复杂文本语法通常还需要独立解析器。
 */
public final class InterpreterPattern {
    // 示例入口只负责组装各角色，无需创建外层对象。
    private InterpreterPattern() {
    }

    /** 所有规则都可对给定的标签集合求值。 */
    interface Expression {
        // 返回标签集合是否符合当前条件。
        boolean matches(Set<String> tags);
    }

    /** 叶子规则，检查一个标签。 */
    static final class Tag implements Expression {
        // 需要匹配的标签名。
        private final String name;

        // 记录条件，标签值在求值时提供。
        Tag(String name) {
            this.name = name;
        }

        /**
         * 判断上下文是否包含目标标签。
         *
         * @param tags 本次求值使用的标签集合
         * @return 当前规则是否成立
         */
        @Override
        public boolean matches(Set<String> tags) {
            return tags.contains(name);
        }
    }

    /** 两个子表达式都必须成立。 */
    static final class And implements Expression {
        // 首先求值的条件。
        private final Expression left;

        // 根据短路规则决定是否求值的条件。
        private final Expression right;

        // 组合两条规则，子节点也可以是复合表达式。
        And(Expression left, Expression right) {
            this.left = left;
            this.right = right;
        }

        /**
         * 左侧为假时跳过右侧。
         *
         * @param tags 本次求值使用的标签集合
         * @return 当前规则是否成立
         */
        @Override
        public boolean matches(Set<String> tags) {
            return left.matches(tags) && right.matches(tags);
        }
    }

    /** 任一子表达式成立即可。 */
    static final class Or implements Expression {
        // 首先求值的条件。
        private final Expression left;

        // 根据短路规则决定是否求值的条件。
        private final Expression right;

        // 组合两条规则，子节点也可以是复合表达式。
        Or(Expression left, Expression right) {
            this.left = left;
            this.right = right;
        }

        /**
         * 左侧为真时跳过右侧。
         *
         * @param tags 本次求值使用的标签集合
         * @return 当前规则是否成立
         */
        @Override
        public boolean matches(Set<String> tags) {
            return left.matches(tags) || right.matches(tags);
        }
    }

    /**
     * 演示解释器模式，输出实际操作结果。
     *
     * @param args 命令行参数，本示例无需传参
     */
    public static void main(String[] args) {
        Expression rule = new And(new Tag("在售"), new Or(new Tag("新品"), new Tag("特价")));
        System.out.println("在售新品：" + rule.matches(Set.of("在售", "新品")));
        System.out.println("下架特价：" + rule.matches(Set.of("特价")));
    }
}

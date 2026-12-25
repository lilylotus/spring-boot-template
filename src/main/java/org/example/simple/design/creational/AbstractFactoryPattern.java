package org.example.simple.design.creational;

/**
 * 抽象工厂模式（创建型）。
 *
 * <p>要解决的问题：页面分别选择按钮和输入框会出现主题混搭，调用方还要记住产品之间的约束。
 * <p>设计目的：同一主题工厂成套创建按钮和输入框。
 * <p>角色与协作：ThemeFactory 同时提供两类控件，页面只接收一个工厂，由具体工厂保证产品族一致。
 * <p>适用场景与取舍：适合整套切换组件。新增主题只需扩展工厂，新增组件种类则要修改所有工厂。
 */
public final class AbstractFactoryPattern {
    // 示例入口只负责组装各角色，无需创建外层对象。
    private AbstractFactoryPattern() {
    }

    /** 第一种抽象产品，表示可点击的控件。 */
    interface Button {
        // 返回按钮外观。
        String label();
    }

    /** 第二种抽象产品，表示文本输入区。 */
    interface Input {
        // 返回输入区的主题样式。
        String style();
    }

    /** 抽象工厂将两种产品的创建绑定到同一主题。 */
    interface ThemeFactory {
        // 创建当前主题的按钮。
        Button button();

        // 创建与按钮配套的输入区。
        Input input();
    }

    /** 浅色产品族，两个无状态控件分别实现对应的函数式接口。 */
    static final class LightTheme implements ThemeFactory {
        /**
         * 创建浅色按钮。
         *
         * @return 与本主题输入框风格一致的按钮
         */
        @Override
        public Button button() {
            return () -> "浅色按钮";
        }

        /**
         * 创建浅色输入框。
         *
         * @return 与本主题按钮风格一致的输入框
         */
        @Override
        public Input input() {
            return () -> "浅色输入框";
        }
    }

    /** 深色产品族，两个无状态控件分别实现对应的函数式接口。 */
    static final class DarkTheme implements ThemeFactory {
        /**
         * 创建深色按钮。
         *
         * @return 与本主题输入框风格一致的按钮
         */
        @Override
        public Button button() {
            return () -> "深色按钮";
        }

        /**
         * 创建深色输入框。
         *
         * @return 与本主题按钮风格一致的输入框
         */
        @Override
        public Input input() {
            return () -> "深色输入框";
        }
    }

    // 页面只接收一次主题选择，所有控件都来自该工厂。
    static String render(ThemeFactory theme) {
        return theme.button().label() + " + " + theme.input().style();
    }

    /**
     * 演示抽象工厂模式，输出实际操作结果。
     *
     * @param args 命令行参数，本示例无需传参
     */
    public static void main(String[] args) {
        System.out.println(render(new LightTheme()));
        System.out.println(render(new DarkTheme()));
    }
}

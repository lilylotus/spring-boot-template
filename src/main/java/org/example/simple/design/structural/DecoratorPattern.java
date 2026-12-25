package org.example.simple.design.structural;

/**
 * 装饰器模式（结构型）。
 *
 * <p>要解决的问题：文本可能需要加粗、斜体或两者组合。给每种顺序创建子类既重复又难扩展。
 * <p>设计目的：按不同顺序组合文本加粗和斜体装饰。
 * <p>角色与协作：装饰器和原文都实现 Text，每层调用内层 render 后只添加自己的标记。
 * <p>适用场景与取舍：适合运行时叠加独立职责。最外层决定最外侧标记，组合时需注意先后顺序。
 */
public final class DecoratorPattern {
    // 示例入口只负责组装各角色，无需创建外层对象。
    private DecoratorPattern() {
    }

    /** 统一渲染契约，允许装饰器继续被包装。 */
    interface Text {
        // 返回当前层生成的文本。
        String render();
    }

    /** 加粗装饰器。 */
    static final class Bold implements Text {
        // 内层可以是原文或另一个装饰器。
        private final Text inner;

        // 保存内层对象，渲染时再获取文本。
        Bold(Text inner) {
            this.inner = inner;
        }

        /**
         * 在内层结果外包裹一对b标签。
         *
         * @return 添加本层样式后的文本
         */
        @Override
        public String render() {
            return "<b>" + inner.render() + "</b>";
        }
    }

    /** 斜体装饰器。 */
    static final class Italic implements Text {
        // 内层可以是原文或另一个装饰器。
        private final Text inner;

        // 保存内层对象，渲染时再获取文本。
        Italic(Text inner) {
            this.inner = inner;
        }

        /**
         * 在内层结果外包裹一对i标签。
         *
         * @return 添加本层样式后的文本
         */
        @Override
        public String render() {
            return "<i>" + inner.render() + "</i>";
        }
    }

    /**
     * 演示装饰器模式，输出实际操作结果。
     *
     * @param args 命令行参数，本示例无需传参
     */
    public static void main(String[] args) {
        Text plain = () -> "标题";
        System.out.println(new Bold(new Italic(plain)).render());
        System.out.println(new Italic(new Bold(plain)).render());
    }
}

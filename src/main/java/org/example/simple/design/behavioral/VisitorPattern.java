package org.example.simple.design.behavioral;

/**
 * 访问者模式（行为型）。
 *
 * <p>要解决的问题：图形类型固定而统计需求常变，把每个统计公式都写进图形会让模型不断膨胀。
 * <p>设计目的：对圆形与矩形分别执行面积和周长计算。
 * <p>角色与协作：Shape.accept 先按元素类型分派，再调用 Visitor 对应的重载，由具体访问者选择公式。
 * <p>适用场景与取舍：适合元素种类稳定、操作常扩展的结构。新增图形时必须同步更新所有访问者。
 */
public final class VisitorPattern {
    // 示例入口只负责组装各角色，无需创建外层对象。
    private VisitorPattern() {
    }

    /** 可访问元素，允许独立操作访问具体图形。 */
    interface Shape {
        // 接收指定访问者并返回该图形的计算结果。
        double accept(Visitor visitor);
    }

    /** 每种元素都有独立重载，新增图形时编译器会检查实现。 */
    interface Visitor {
        // 按圆形的半径计算。
        double visit(Circle circle);

        // 按矩形的宽高计算。
        double visit(Rectangle rectangle);
    }

    /** 圆形元素，保存半径。 */
    static final class Circle implements Shape {
        // 圆的半径，单位为厘米。
        final double radius;

        // 保存示例给出的正半径。
        Circle(double radius) {
            this.radius = radius;
        }

        /**
         * 此处 this 的具体类型决定调用哪一个 visit 重载。
         *
         * @param visitor 选定的计算操作
         * @return 访问者对当前图形的计算结果
         */
        @Override
        public double accept(Visitor visitor) {
            return visitor.visit(this);
        }
    }

    /** 矩形元素，保存宽和高。 */
    static final class Rectangle implements Shape {
        // 矩形宽度，单位为厘米。
        final double width;

        // 矩形高度，单位为厘米。
        final double height;

        // 保存示例给出的正宽高。
        Rectangle(double width, double height) {
            this.width = width;
            this.height = height;
        }

        /**
         * 此处 this 的具体类型决定调用哪一个 visit 重载。
         *
         * @param visitor 选定的计算操作
         * @return 访问者对当前图形的计算结果
         */
        @Override
        public double accept(Visitor visitor) {
            return visitor.visit(this);
        }
    }

    /** 面积访问者，结果单位为平方厘米。 */
    static final class Area implements Visitor {
        /**
         * 按圆周率与半径平方的乘积计算面积。
         *
         * @param circle 待计算的圆形
         * @return 面积，单位为平方厘米
         */
        @Override
        public double visit(Circle circle) {
            return Math.PI * circle.radius * circle.radius;
        }

        /**
         * 矩形面积等于宽高之积。
         *
         * @param rectangle 待计算的矩形
         * @return 面积，单位为平方厘米
         */
        @Override
        public double visit(Rectangle rectangle) {
            return rectangle.width * rectangle.height;
        }
    }

    /** 周长访问者，结果单位为厘米。 */
    static final class Perimeter implements Visitor {
        /**
         * 按两倍圆周率与半径的乘积计算周长。
         *
         * @param circle 待计算的圆形
         * @return 周长，单位为厘米
         */
        @Override
        public double visit(Circle circle) {
            return 2 * Math.PI * circle.radius;
        }

        /**
         * 矩形周长等于宽高之和的两倍。
         *
         * @param rectangle 待计算的矩形
         * @return 周长，单位为厘米
         */
        @Override
        public double visit(Rectangle rectangle) {
            return 2 * (rectangle.width + rectangle.height);
        }
    }

    /**
     * 演示访问者模式，输出实际操作结果。
     *
     * @param args 命令行参数，本示例无需传参
     */
    public static void main(String[] args) {
        Visitor area = new Area();
        Visitor perimeter = new Perimeter();
        for (Shape shape : new Shape[]{new Circle(3), new Rectangle(4, 5)}) {
            System.out.println("面积：" + shape.accept(area) + "，周长：" + shape.accept(perimeter));
        }
    }
}

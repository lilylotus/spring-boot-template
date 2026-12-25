package org.example.simple.design.structural;

/**
 * 适配器模式（结构型）。
 *
 * <p>要解决的问题：仪表盘只识别摄氏度，旧传感器却只提供华氏读数，在各页面换算会重复代码。
 * <p>设计目的：把旧式华氏温度接口适配为摄氏温度接口。
 * <p>角色与协作：CelsiusSensor 定义目标接口，Adapter 包装旧设备并在读取时转换单位。
 * <p>适用场景与取舍：适合无法修改的旧接口。新增单位要明确换算方向，避免对同一读数重复转换。
 */
public final class AdapterPattern {
    // 示例入口只负责组装各角色，无需创建外层对象。
    private AdapterPattern() {
    }

    /** 仪表盘依赖的目标接口。 */
    interface CelsiusSensor {
        // 返回当前摄氏温度。
        double celsius();
    }

    /** 旧设备只提供华氏温度。 */
    static final class LegacySensor {
        // 模拟硬件读数，单位为华氏度。
        private final double reading;

        // 用指定的华氏读数模拟传感器。
        LegacySensor(double reading) {
            this.reading = reading;
        }

        // 按原设备协议读取数值。
        double fahrenheit() {
            return reading;
        }
    }

    /** 对象适配器，持有旧设备并履行新接口。 */
    static final class Adapter implements CelsiusSensor {
        // 被适配的设备，保留原始数据。
        private final LegacySensor source;

        // 绑定设备，不提前缓存换算结果。
        Adapter(LegacySensor source) {
            this.source = source;
        }

        /**
         * 按摄氏与华氏的零点差和刻度比例换算。
         *
         * @return 换算后的摄氏温度
         */
        @Override
        public double celsius() {
            // 使用浮点除法，保留非整数温度。
            return (source.fahrenheit() - 32) * 5.0 / 9.0;
        }
    }

    /**
     * 演示适配器模式，输出实际操作结果。
     *
     * @param args 命令行参数，本示例无需传参
     */
    public static void main(String[] args) {
        CelsiusSensor sensor = new Adapter(new LegacySensor(77));
        System.out.println("当前温度：" + sensor.celsius() + "℃");
    }
}

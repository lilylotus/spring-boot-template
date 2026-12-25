package org.example.simple.design.creational;

import java.util.Arrays;
import java.util.stream.Collectors;

/**
 * 工厂方法模式（创建型）。
 *
 * <p>要解决的问题：导出流程如果按文件格式分支创建对象，每次增加格式都得改动已有流程。
 * <p>设计目的：导出流程调用子类实现的工厂方法创建导出器。
 * <p>角色与协作：ExportJob 只依赖 Exporter，具体任务重写 createExporter，决定实例化哪种产品。
 * <p>适用场景与取舍：适合流程稳定而产品类型常变的场合。每增加一种格式，需增加对应的创建者。
 */
public final class FactoryMethodPattern {
    // 示例入口只负责组装各角色，无需创建外层对象。
    private FactoryMethodPattern() {
    }

    /** 产品契约，负责将一行字段转换为目标文本。 */
    interface Exporter {
        // 按原顺序输出各字段，不修改调用者的数组。
        String format(String[] fields);
    }

    /** 具体产品，按 CSV 规则引用字段。 */
    static final class CsvExporter implements Exporter {
        /**
         * 用双引号包围字段，字段内的双引号写两次。
         *
         * @param fields 按列排列的非空字段数组
         * @return 格式化后的一行文本
         */
        @Override
        public String format(String[] fields) {
            return Arrays.stream(fields)
                    .map(value -> "\"" + value.replace("\"", "\"\"") + "\"")
                    .collect(Collectors.joining(","));
        }
    }

    /** 具体产品，提供便于阅读的纯文本。 */
    static final class TextExporter implements Exporter {
        /**
         * 用空格分隔字段，保留原始内容。
         *
         * @param fields 按列排列的非空字段数组
         * @return 格式化后的一行文本
         */
        @Override
        public String format(String[] fields) {
            return String.join(" ", fields);
        }
    }

    /** 创建者固定导出流程，具体产品由工厂方法决定。 */
    abstract static class ExportJob {
        // 由具体任务提供与格式匹配的导出器。
        abstract Exporter createExporter();

        // 统一校验空行，再委托产品格式化。
        final String export(String... fields) {
            if (fields.length == 0) {
                throw new IllegalArgumentException("导出行不能为空");
            }
            // 调用子类的工厂方法，无需在此判断格式。
            return createExporter().format(fields);
        }
    }

    /** 具体创建者，负责CSV任务。 */
    static final class CsvJob extends ExportJob {
        /** 每次导出使用独立的格式化对象。 */
        @Override
        Exporter createExporter() {
            return new CsvExporter();
        }
    }

    /** 具体创建者，负责纯文本任务。 */
    static final class TextJob extends ExportJob {
        /** 每次导出使用独立的格式化对象。 */
        @Override
        Exporter createExporter() {
            return new TextExporter();
        }
    }

    /**
     * 演示工厂方法模式，输出实际操作结果。
     *
     * @param args 命令行参数，本示例无需传参
     */
    public static void main(String[] args) {
        for (ExportJob job : new ExportJob[]{new CsvJob(), new TextJob()}) {
            System.out.println(job.export("苹果", "三斤"));
        }
    }
}

package org.example.simple.design.behavioral;

import java.util.ArrayList;
import java.util.List;

/**
 * 模板方法模式（行为型）。
 *
 * <p>要解决的问题：不同格式的导入器各写一遍读取与保存流程，容易遗漏校验或在解析失败前写入数据。
 * <p>设计目的：固定数据导入的读取、解析与保存顺序，由子类定制解析。
 * <p>角色与协作：Importer 用 final 方法固定读取、解析和保存的先后顺序，子类只实现 parse。
 * <p>适用场景与取舍：适合骨架稳定且少数步骤变化的流程。若执行顺序也需自由调整，应考虑组合独立步骤。
 */
public final class TemplateMethodPattern {
    // 示例入口只负责组装各角色，无需创建外层对象。
    private TemplateMethodPattern() {
    }

    /** 导入流程骨架，使用内存列表模拟保存结果。 */
    abstract static class Importer {
        // 记录实际执行步骤，便于观察失败位置。
        private final List<String> steps = new ArrayList<>();

        // 本次成功解析后写入的数据。
        private final List<String> stored = new ArrayList<>();

        // 按统一顺序处理一批输入，返回这批数据的只读副本。
        final List<String> process(String source) {
            steps.clear();
            String raw = read(source);
            steps.add("解析");
            List<String> fields = parse(raw);
            // 解析正常返回后才替换已有结果。
            save(fields);
            return List.copyOf(stored);
        }

        // 模拟读取一行文本，拒绝空白输入。
        private String read(String source) {
            steps.add("读取");
            if (source.isBlank()) {
                throw new IllegalArgumentException("输入不能为空");
            }
            // 制表符可能表示首尾空列，读取阶段必须保留原始分隔符。
            return source;
        }

        // 由具体格式决定如何拆分字段。
        abstract List<String> parse(String raw);

        // 替换上次的结果，避免多次执行累积数据。
        private void save(List<String> fields) {
            steps.add("保存");
            stored.clear();
            stored.addAll(fields);
        }

        // 返回最近一次执行的步骤快照。
        final List<String> trace() {
            return List.copyOf(steps);
        }
    }

    /** 解析以逗号分隔的简单文本，不处理引号转义。 */
    static final class CommaImporter extends Importer {
        /** 保留末尾的空字段，使列数与输入保持一致。 */
        @Override
        List<String> parse(String raw) {
            return List.of(raw.split(",", -1));
        }
    }

    /** 解析以制表符分隔的简单文本，不处理引号转义。 */
    static final class TabImporter extends Importer {
        /** 保留末尾的空字段，使列数与输入保持一致。 */
        @Override
        List<String> parse(String raw) {
            return List.of(raw.split("\t", -1));
        }
    }

    /**
     * 演示模板方法模式，输出实际操作结果。
     *
     * @param args 命令行参数，本示例无需传参
     */
    public static void main(String[] args) {
        Importer first = new CommaImporter();
        Importer second = new TabImporter();
        System.out.println(first.process("甲,乙") + " " + first.trace());
        System.out.println(second.process("丙\t丁") + " " + second.trace());
    }
}

package org.example.simple.design.creational;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * 建造者模式（创建型）。
 *
 * <p>要解决的问题：报表的章节数不固定，可选页脚和必填标题混在构造参数中容易漏填或传错。
 * <p>设计目的：逐步设置报表标题、章节与页脚。
 * <p>角色与协作：Builder 逐步收集参数，在 build 时统一校验并生成不可变的 Report。
 * <p>适用场景与取舍：适合可选字段多、构造有约束的对象。复用建造者时要留意之前积累的章节。
 */
public final class BuilderPattern {
    // 示例入口只负责组装各角色，无需创建外层对象。
    private BuilderPattern() {
    }

    /** 最终报表只保存构建完成时的值。 */
    static final class Report {
        // 必填标题。
        final String title;

        // 按添加顺序保存的只读章节。
        final List<String> sections;

        // 可选页脚，默认留空。
        final String footer;

        // 截取构建状态，隔离后续对建造者的修改。
        private Report(Builder source) {
            title = source.title;
            // 字符串不可变，只需复制列表结构。
            sections = List.copyOf(source.sections);
            footer = source.footer;
        }
    }

    /** 可变的建造者，仅供一次构建流程逐步配置。 */
    static final class Builder {
        // 暂存标题，最终构建时检查。
        private String title;

        // 待加入报表的有序章节。
        private final List<String> sections = new ArrayList<>();

        // 未指定时不显示页脚。
        private String footer = "";

        // 设置标题并返回当前建造者。
        Builder title(String value) {
            title = value;
            return this;
        }

        // 追加一个非空章节并继续配置。
        Builder section(String value) {
            sections.add(Objects.requireNonNull(value));
            return this;
        }

        // 指定页脚，可传空串取消显示。
        Builder footer(String value) {
            footer = Objects.requireNonNull(value);
            return this;
        }

        // 标题缺失或仅含空白时拒绝构建，避免发布残缺报表。
        Report build() {
            if (title == null || title.isBlank()) {
                throw new IllegalStateException("必须填写报表标题");
            }
            return new Report(this);
        }
    }

    /**
     * 演示建造者模式，输出实际操作结果。
     *
     * @param args 命令行参数，本示例无需传参
     */
    public static void main(String[] args) {
        Report report = new Builder().title("周报").section("进度").section("计划").footer("研发组").build();
        System.out.println(report.title + report.sections + report.footer);
    }
}

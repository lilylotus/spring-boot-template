package org.example.simple.design.creational;

import java.util.ArrayList;
import java.util.List;

/**
 * 原型模式（创建型）。
 *
 * <p>要解决的问题：同类文档每次从头录入章节成本高，直接共享模板列表又会让一次编辑污染所有副本。
 * <p>设计目的：从文档模板复制包含可变章节列表的副本。
 * <p>角色与协作：调用方通过 Prototype 请求副本，Document 自己决定哪些字段可共享、哪些必须复制。
 * <p>适用场景与取舍：适合已有样本且初始化昂贵的对象。章节若变为可变对象，复制列表时还要逐项复制。
 */
public final class PrototypePattern {
    // 示例入口只负责组装各角色，无需创建外层对象。
    private PrototypePattern() {
    }

    /** 原型契约，以类型参数保留副本类型。 */
    interface Prototype<T> {
        // 返回可独立修改的新实例。
        T copy();
    }

    /** 具体原型负责管理自己的章节集合。 */
    static final class Document implements Prototype<Document> {
        // 文档私有的章节顺序，元素为不可变字符串。
        private final List<String> sections;

        // 从给定章节建立独立列表，隔离外部集合的变更。
        Document(List<String> source) {
            sections = new ArrayList<>(source);
        }

        /**
         * 利用复制构造逻辑创建新的文档和章节列表。
         *
         * @return 具有独立章节列表的文档副本
         */
        @Override
        public Document copy() {
            return new Document(sections);
        }

        // 只在当前文档末尾追加章节。
        void append(String section) {
            sections.add(section);
        }

        // 返回只读快照，避免调用者绕过编辑方法。
        List<String> contents() {
            return List.copyOf(sections);
        }
    }

    /**
     * 演示原型模式，输出实际操作结果。
     *
     * @param args 命令行参数，本示例无需传参
     */
    public static void main(String[] args) {
        Document template = new Document(List.of("背景", "目标"));
        Document draft = template.copy();
        draft.append("实施方案");
        System.out.println("原型：" + template.contents() + "，副本：" + draft.contents());
    }
}

package org.example.simple.design.behavioral;

import java.util.ArrayList;
import java.util.List;

/**
 * 备忘录模式（行为型）。
 *
 * <p>要解决的问题：若历史管理器逐个读写编辑器的私有字段，增加新字段后容易漏存或错误恢复。
 * <p>设计目的：编辑器生成不公开内部细节的快照。
 * <p>角色与协作：Editor 自行创建并恢复 Snapshot，History 通过不透明的 Memento 保存版本，无需知道正文结构。
 * <p>适用场景与取舍：适合需要跳回任意版本的场景。完整快照会占用内存，实际应用应限制保存数量。
 */
public final class MementoPattern {
    // 示例入口只负责组装各角色，无需创建外层对象。
    private MementoPattern() {
    }

    /** 对保管者公开的标记接口，不提供读取正文的方法。 */
    interface Memento {
    }

    /** 具体备忘录，封装保存时的不可变正文。 */
    private static final class Snapshot implements Memento {
        // 保存时的文本，后续编辑不会修改该字符串。
        private final String text;

        // 仅允许示例内部创建快照。
        private Snapshot(String text) {
            this.text = text;
        }
    }

    /** 发起人独占文档的读写与恢复规则。 */
    static final class Editor {
        // 当前版本正文。
        private String text = "";

        // 替换当前内容，保留以前生成的快照。
        void edit(String value) {
            text = value;
        }

        // 读取当前版本的正文。
        String content() {
            return text;
        }

        // 创建不依赖当前编辑器后续修改的备忘录。
        Memento save() {
            return new Snapshot(text);
        }

        // 恢复兼容的快照，遇到未知格式时保留当前状态。
        void restore(Memento saved) {
            if (!(saved instanceof Snapshot snapshot)) {
                throw new IllegalArgumentException("无法识别的快照");
            }
            text = snapshot.text;
        }
    }

    /** 保管者只管理版本位置，不解释快照内容。 */
    static final class History {
        // 按保存时间排列的备忘录。
        private final List<Memento> versions = new ArrayList<>();

        // 保存备忘录并返回从零开始的版本号。
        int add(Memento saved) {
            versions.add(saved);
            return versions.size() - 1;
        }

        // 按版本号读取，不移除快照，越界时由列表抛出异常。
        Memento get(int version) {
            return versions.get(version);
        }
    }

    /**
     * 演示备忘录模式，输出实际操作结果。
     *
     * @param args 命令行参数，本示例无需传参
     */
    public static void main(String[] args) {
        Editor editor = new Editor();
        History history = new History();
        editor.edit("初稿");
        int version = history.add(editor.save());
        editor.edit("修订稿");
        System.out.println("当前：" + editor.content());
        editor.restore(history.get(version));
        System.out.println("恢复后：" + editor.content());
    }
}

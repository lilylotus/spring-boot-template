package org.example.simple.design.behavioral;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Objects;

/**
 * 命令模式（行为型）。
 *
 * <p>要解决的问题：按钮直接修改文本时，撤销栈无法知道每次编辑做了什么，也难以加入新操作。
 * <p>设计目的：把编辑器追加操作封装为可撤销命令。
 * <p>角色与协作：Append 把接收者和参数封装成命令，History 仅负责执行和倒序撤销，Editor 管理文本。
 * <p>适用场景与取舍：适合同一文档按顺序编辑。若允许绕过历史直接修改内容，按长度撤销可能删除错误文本。
 */
public final class CommandPattern {
    // 示例入口只负责组装各角色，无需创建外层对象。
    private CommandPattern() {
    }

    /** 可被统一调度和撤销的操作。 */
    interface Command {
        // 执行一次操作。
        void execute();

        // 逆转最近一次执行产生的变化。
        void undo();
    }

    /** 命令接收者，负责实际的文本修改。 */
    static final class Editor {
        // 可变正文，仅由命令修改。
        private final StringBuilder text = new StringBuilder();

        // 追加指定内容，保留已有文本。
        void append(String value) {
            text.append(value);
        }

        // 移除最后追加的指定数量的 UTF-16 代码单元。
        void removeLast(int count) {
            text.delete(text.length() - count, text.length());
        }

        // 返回当前内容的不可变副本。
        String content() {
            return text.toString();
        }
    }

    /** 追加命令保存操作目标和撤销所需的参数。 */
    static final class Append implements Command {
        // 被编辑的文档。
        private final Editor editor;

        // 一次执行所追加的非空文本。
        private final String value;

        // 固定接收者和追加内容，创建命令时不修改文档。
        Append(Editor editor, String value) {
            this.editor = editor;
            this.value = Objects.requireNonNull(value);
        }

        /** 将预先保存的文字追加到文末。 */
        @Override
        public void execute() {
            editor.append(value);
        }

        /** 按本次追加的长度撤销，要求后来执行的命令已经撤销。 */
        @Override
        public void undo() {
            editor.removeLast(value.length());
        }
    }

    /** 调用者维护成功执行的命令栈。 */
    static final class History {
        // 栈顶是最近完成的命令。
        private final Deque<Command> done = new ArrayDeque<>();

        // 先执行再入栈，执行失败的命令不参与撤销。
        void run(Command command) {
            command.execute();
            done.push(command);
        }

        // 撤销最近的命令，历史为空时返回 false。
        boolean undo() {
            if (done.isEmpty()) {
                return false;
            }
            // 逆操作成功后才移除记录。
            done.peek().undo();
            done.pop();
            return true;
        }
    }

    /**
     * 演示命令模式，输出实际操作结果。
     *
     * @param args 命令行参数，本示例无需传参
     */
    public static void main(String[] args) {
        Editor editor = new Editor();
        History history = new History();
        history.run(new Append(editor, "草稿"));
        history.run(new Append(editor, "第二版"));
        System.out.println(editor.content());
        history.undo();
        System.out.println("撤销后：" + editor.content());
    }
}

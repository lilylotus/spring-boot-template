package org.example.simple.design.behavioral;

import java.util.Iterator;
import java.util.List;
import java.util.NoSuchElementException;

/**
 * 迭代器模式（行为型）。
 *
 * <p>要解决的问题：如果书架直接暴露内部容器，调用者会依赖存储细节；共享游标还会造成遍历互相干扰。
 * <p>设计目的：隐藏书架的内部存储并提供独立游标。
 * <p>角色与协作：Shelf 只提供迭代入口，每次创建独立的 Cursor，游标在不可变书目上记录当前位置。
 * <p>适用场景与取舍：适合按统一协议访问集合。需要倒序时可增加新游标，动态集合则要约定并发修改语义。
 */
public final class IteratorPattern {
    // 示例入口只负责组装各角色，无需创建外层对象。
    private IteratorPattern() {
    }

    /** 聚合对象隐藏书目存储。 */
    static final class Shelf implements Iterable<String> {
        // 固定的上架顺序，可安全共享给多个游标。
        private final List<String> books;

        // 按传入次序保存书名。
        Shelf(String... titles) {
            books = List.of(titles);
        }

        /**
         * 每次从首本开始，返回独立游标。
         *
         * @return 从书架首项开始的独立迭代器
         */
        @Override
        public Iterator<String> iterator() {
            return new Cursor(books);
        }
    }

    /** 具体迭代器，管理单次遍历进度。 */
    static final class Cursor implements Iterator<String> {
        // 引用只读书目，无需复制整份数据。
        private final List<String> books;

        // 下一本书的索引，初始指向首项。
        private int index;

        // 绑定本次遍历的书目。
        Cursor(List<String> books) {
            this.books = books;
        }

        /**
         * 只探测剩余项，不移动游标。
         *
         * @return 还有书目可读时为真
         */
        @Override
        public boolean hasNext() {
            return index < books.size();
        }

        /**
         * 取出当前项并前进，耗尽时抛出 NoSuchElementException。
         *
         * @return 当前书名
         * @throws NoSuchElementException 游标已到达末尾
         */
        @Override
        public String next() {
            if (!hasNext()) {
                throw new NoSuchElementException("书架已遍历完毕");
            }
            return books.get(index++);
        }
    }

    /**
     * 演示迭代器模式，输出实际操作结果。
     *
     * @param args 命令行参数，本示例无需传参
     */
    public static void main(String[] args) {
        Shelf shelf = new Shelf("设计模式", "重构");
        for (String title : shelf) {
            System.out.println("书名：" + title);
        }
    }
}

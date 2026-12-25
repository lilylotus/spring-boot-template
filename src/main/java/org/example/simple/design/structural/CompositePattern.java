package org.example.simple.design.structural;

import java.util.List;

/**
 * 组合模式（结构型）。
 *
 * <p>要解决的问题：文件与目录层次不定，如果调用者自行区分节点类型，每个统计入口都要重写递归。
 * <p>设计目的：用统一接口计算文件和嵌套目录大小。
 * <p>角色与协作：Entry 统一大小查询，File 返回自身大小，Directory 将同一请求递归交给子节点。
 * <p>适用场景与取舍：适合树形结构。构造后固定子节点可防止后续成环，但极深目录需考虑递归栈限制。
 */
public final class CompositePattern {
    // 示例入口只负责组装各角色，无需创建外层对象。
    private CompositePattern() {
    }

    /** 叶子和容器共同遵守的大小查询协议。 */
    interface Entry {
        // 以字节数返回当前节点及其内容的大小。
        long bytes();
    }

    /** 叶子节点直接持有字节数。 */
    static final class File implements Entry {
        // 非负文件长度，单位为字节。
        private final long size;

        // 拒绝负长度，防止汇总时抵消其他文件。
        File(long size) {
            if (size < 0) {
                throw new IllegalArgumentException("文件大小不能为负数");
            }
            this.size = size;
        }

        /**
         * 叶子无需继续遍历。
         *
         * @return 当前节点对应的字节总数
         */
        @Override
        public long bytes() {
            return size;
        }
    }

    /** 组合节点，允许文件和子目录混排。 */
    static final class Directory implements Entry {
        // 构造时固定的直接子节点列表。
        private final List<Entry> children;

        // 复制传入的节点序列，允许空目录。
        Directory(Entry... entries) {
            children = List.of(entries);
        }

        /**
         * 汇总各直接子节点，超出长整数范围时抛出算术异常。
         *
         * @return 当前节点对应的字节总数
         * @throws ArithmeticException 汇总结果超出长整数范围
         */
        @Override
        public long bytes() {
            long total = 0;
            for (Entry child : children) {
                // 子目录自行汇总下级内容，父节点无需再次遍历其后代。
                total = Math.addExact(total, child.bytes());
            }
            return total;
        }
    }

    /**
     * 演示组合模式，输出实际操作结果。
     *
     * @param args 命令行参数，本示例无需传参
     */
    public static void main(String[] args) {
        Entry root = new Directory(new File(20), new Directory(new File(12), new File(8)));
        System.out.println("目录总大小：" + root.bytes() + " 字节");
    }
}

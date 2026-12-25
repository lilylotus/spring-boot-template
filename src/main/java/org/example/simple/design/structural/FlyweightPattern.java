package org.example.simple.design.structural;

import java.util.HashMap;
import java.util.Map;

/**
 * 享元模式（结构型）。
 *
 * <p>要解决的问题：长文档里同一字符出现多次，逐次保存相同的字形数据会占用额外内存。
 * <p>设计目的：共享不可变字形，位置由每次绘制提供。
 * <p>角色与协作：GlyphFactory 按字符缓存 Glyph，绘制时单独传入坐标，避免共享对象保存上次位置。
 * <p>适用场景与取舍：适合重复率高的不可变数据。若字体或字号也影响字形，应将其纳入缓存键。
 */
public final class FlyweightPattern {
    // 示例入口只负责组装各角色，无需创建外层对象。
    private FlyweightPattern() {
    }

    /** 共享的内部状态只与字符有关。 */
    static final class Glyph {
        // 用于模拟字形的不可变字符。
        private final char symbol;

        // 仅由工厂在缓存未命中时创建。
        private Glyph(char symbol) {
            this.symbol = symbol;
        }

        // 将本次坐标与共享字符组合成绘制指令，不保存坐标。
        String draw(int x, int y) {
            return symbol + "位置(" + x + "," + y + ")";
        }
    }

    /** 管理单个排版任务中的共享字形，按需创建。 */
    static final class GlyphFactory {
        // 仅在当前工厂内复用，任务结束即可一起释放。
        private final Map<Character, Glyph> cache = new HashMap<>();

        // 相同字符返回同一对象，此缓存限单线程使用。
        Glyph get(char symbol) {
            return cache.computeIfAbsent(symbol, Glyph::new);
        }
    }

    /**
     * 演示享元模式，输出实际操作结果。
     *
     * @param args 命令行参数，本示例无需传参
     */
    public static void main(String[] args) {
        GlyphFactory factory = new GlyphFactory();
        Glyph first = factory.get('山');
        Glyph second = factory.get('山');
        System.out.println(first.draw(1, 2) + "，" + second.draw(3, 4));
        System.out.println("共享字形：" + (first == second));
    }
}

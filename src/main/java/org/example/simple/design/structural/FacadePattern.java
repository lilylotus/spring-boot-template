package org.example.simple.design.structural;

import java.util.List;

/**
 * 外观模式（结构型）。
 *
 * <p>要解决的问题：每个播放入口都需要知道设备启停顺序，漏掉步骤会出现有画面却没有声音的问题。
 * <p>设计目的：通过家庭影院入口按序控制投影、音响和播放器。
 * <p>角色与协作：Cinema 对外提供播放和关闭两个动作，依次调用投影、音响与播放器并返回操作记录。
 * <p>适用场景与取舍：适合高频且固定的跨组件流程。设备的细节留在子系统中，避免外观承担全部职责。
 */
public final class FacadePattern {
    // 示例入口只负责组装各角色，无需创建外层对象。
    private FacadePattern() {
    }

    /** 子系统，模拟投影设备。 */
    static final class Projector {
        // 模拟启动投影并返回操作回执。
        String start() {
            return "启动投影";
        }

        // 模拟关闭投影并返回操作回执。
        String stop() {
            return "关闭投影";
        }
    }

    /** 子系统，模拟音响设备。 */
    static final class Audio {
        // 模拟启动音响并返回操作回执。
        String start() {
            return "启动音响";
        }

        // 模拟关闭音响并返回操作回执。
        String stop() {
            return "关闭音响";
        }
    }

    /** 子系统，模拟播放器设备。 */
    static final class Player {
        // 模拟启动播放器并返回操作回执。
        String start() {
            return "启动播放器";
        }

        // 模拟关闭播放器并返回操作回执。
        String stop() {
            return "关闭播放器";
        }
    }

    /** 影院外观，集中维护设备协作顺序。 */
    static final class Cinema {
        // 负责画面输出。
        private final Projector projector = new Projector();

        // 负责声音输出。
        private final Audio audio = new Audio();

        // 产生媒体信号。
        private final Player player = new Player();

        // 从左到右启动设备，输出就绪后再播放。
        List<String> play() {
            return List.of(projector.start(), audio.start(), player.start());
        }

        // 停止信号源后，再按相反顺序关闭输出设备。
        List<String> shutdown() {
            return List.of(player.stop(), audio.stop(), projector.stop());
        }
    }

    /**
     * 演示外观模式，输出实际操作结果。
     *
     * @param args 命令行参数，本示例无需传参
     */
    public static void main(String[] args) {
        Cinema cinema = new Cinema();
        System.out.println(cinema.play());
        System.out.println(cinema.shutdown());
    }
}

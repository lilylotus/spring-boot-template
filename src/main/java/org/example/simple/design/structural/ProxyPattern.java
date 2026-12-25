package org.example.simple.design.structural;

import java.util.function.Function;

/**
 * 代理模式（结构型）。
 *
 * <p>要解决的问题：图片列表只需文件名，若列表初始化时加载全部原图，会浪费时间和内存。
 * <p>设计目的：图片代理推迟真实图片加载。
 * <p>角色与协作：ImageProxy 与 RealImage 实现同一接口，代理直接提供名称，首次显示才委托加载器构建真实对象。
 * <p>适用场景与取舍：适合单线程按需加载。多线程共享时需要同步首次加载，还要考虑缓存何时释放。
 */
public final class ProxyPattern {
    // 示例入口只负责组装各角色，无需创建外层对象。
    private ProxyPattern() {
    }

    /** 代理与真实对象共同接受的请求。 */
    interface Image {
        // 返回资源名，不要求加载图像。
        String name();

        // 返回实际显示结果。
        String display();
    }

    /** 真实主题，在内存中模拟已加载的图片。 */
    static final class RealImage implements Image {
        // 已加载图片的资源名称。
        private final String file;

        // 保存加载器提供的名称。
        RealImage(String file) {
            this.file = file;
        }

        /**
         * 返回当前图片名称。
         *
         * @return 原始图片文件名
         */
        @Override
        public String name() {
            return file;
        }

        /**
         * 生成真实图片的显示信息。
         *
         * @return 当前图片的显示信息
         */
        @Override
        public String display() {
            return "显示图片：" + file;
        }
    }

    /** 虚拟代理，控制真实图片的创建时机。 */
    static final class ImageProxy implements Image {
        // 供列表直接读取的轻量元数据。
        private final String file;

        // 调用方提供的图片构造逻辑。
        private final Function<String, RealImage> loader;

        // 首次显示前为空，成功加载后复用。
        private RealImage target;

        // 只保存资源标识和加载方式，不执行加载。
        ImageProxy(String file, Function<String, RealImage> loader) {
            this.file = file;
            this.loader = loader;
        }

        /**
         * 读取名称不触发加载。
         *
         * @return 原始图片文件名
         */
        @Override
        public String name() {
            return file;
        }

        /**
         * 仅在首次显示时创建真实图片，后续直接委托。
         *
         * @return 当前图片的显示信息
         */
        @Override
        public String display() {
            if (target == null) {
                // 加载失败时保留空引用，允许下次显示重试。
                target = loader.apply(file);
            }
            return target.display();
        }
    }

    /**
     * 演示代理模式，输出实际操作结果。
     *
     * @param args 命令行参数，本示例无需传参
     */
    public static void main(String[] args) {
        Image proxy = new ImageProxy("山景.png", file -> {
            System.out.println("加载原图：" + file);
            return new RealImage(file);
        });
        System.out.println("列表：" + proxy.name());
        System.out.println(proxy.display());
        System.out.println(proxy.display());
    }
}

package org.example.simple.design.creational;

import java.util.function.Supplier;

/**
 * 单例模式（创建型）。
 *
 * <p>要解决的问题：多个线程各自初始化配置会重复消耗资源，缺少同步的延迟初始化还可能产生多个实例。
 * <p>设计目的：限制构造入口，为同一类加载器中的调用方提供唯一、可安全访问的配置实例。
 * <p>角色与协作：下列五种实现各自维护一个单例，访问方通过静态方法或枚举常量获取实例。
 * 配置接口只统一读取方式，实例的创建时机和发布机制由各实现独立决定。
 * <p>适用场景与取舍：配置必须共享且保持只读时可使用单例。简单场景优先考虑静态持有类或枚举。
 * 如果需要多套配置或按请求替换配置，应考虑显式传入依赖。安全发布也不能代替对后续可变状态的同步。
 */
public final class SingletonPattern {
    // 仅用于对照不同实现，外层类不持有任何单例对象。
    private SingletonPattern() {
    }

    /** 各实现共用的读取契约，使演示和测试能够以相同方式检查配置。 */
    interface PageConfig {
        // 返回每页允许展示的记录数。
        int pageSize();
    }

    /** 饿汉式（静态常量）。初始化 EagerConfig 时就创建实例。适合构造成本低且经常使用的配置。 */
    static final class EagerConfig implements PageConfig {
        // JVM 在类初始化完成后才允许其他线程使用该类，实例无需额外加锁。
        private static final EagerConfig INSTANCE = new EagerConfig();

        // 每页记录数在构造时确定，之后不再修改。
        private final int pageSize;

        // 构造入口仅供内部初始化逻辑使用，调用者无法自行创建配置。
        private EagerConfig() {
            pageSize = 20;
        }

        // 直接读取已经初始化的常量引用。
        static EagerConfig instance() {
            return INSTANCE;
        }

        /**
         * 读取已初始化的分页配置。
         *
         * @return 每页记录数
         */
        @Override
        public int pageSize() {
            return pageSize;
        }
    }

    /** 懒汉式（同步方法）。首次调用时创建。适合希望延迟初始化、访问频率较低且优先考虑可读性的场景。 */
    static final class SynchronizedConfig implements PageConfig {
        // 所有读写都在同一个类监视器下完成，因此无需 volatile。
        private static SynchronizedConfig shared;

        // 每页记录数在构造时确定，之后不再修改。
        private final int pageSize;

        // 构造入口仅供内部初始化逻辑使用，调用者无法自行创建配置。
        private SynchronizedConfig() {
            pageSize = 20;
        }

        // 静态同步方法锁住 SynchronizedConfig.class，后续每次访问也要获得该锁。
        static synchronized SynchronizedConfig instance() {
            if (shared == null) {
                shared = new SynchronizedConfig();
            }
            return shared;
        }

        /**
         * 读取已初始化的分页配置。
         *
         * @return 每页记录数
         */
        @Override
        public int pageSize() {
            return pageSize;
        }
    }

    /** 双重检查锁（DCL）。首次创建时加锁，初始化后走无锁读取路径。适合需要显式控制延迟初始化的高频访问。 */
    static final class DoubleCheckedConfig implements PageConfig {
        // volatile 写入与后续读取建立可见性保证，使未获取锁的线程也能看到完成初始化的对象。
        private static volatile DoubleCheckedConfig shared;

        // 每页记录数在构造时确定，之后不再修改。
        private final int pageSize;

        // 构造入口仅供内部初始化逻辑使用，调用者无法自行创建配置。
        private DoubleCheckedConfig() {
            pageSize = 20;
        }

        // 两次检查分别用于跳过不必要的加锁，以及防止等待锁的线程重复创建实例。
        static DoubleCheckedConfig instance() {
            // 常用路径只读一次 volatile 字段，之后直接使用局部引用。
            DoubleCheckedConfig result = shared;
            if (result == null) {
                synchronized (DoubleCheckedConfig.class) {
                    // 等待期间别的线程可能已经完成初始化，必须重新读取共享字段。
                    result = shared;
                    if (result == null) {
                        result = new DoubleCheckedConfig();
                        shared = result;
                    }
                }
            }
            return result;
        }

        /**
         * 读取已初始化的分页配置。
         *
         * @return 每页记录数
         */
        @Override
        public int pageSize() {
            return pageSize;
        }
    }

    /** 静态持有类。访问 Config 本身不会触发 Holder 初始化。适合无需参数、希望按需加载的只读配置。 */
    static final class Config implements PageConfig {
        // 每页记录数在构造时确定，之后不再修改。
        final int pageSize;

        // 构造入口仅供内部初始化逻辑使用，调用者无法自行创建配置。
        private Config() {
            pageSize = 20;
        }

        // 首次读取持有类的字段才触发初始化，后续访问直接复用同一引用。
        static Config instance() {
            return Holder.INSTANCE;
        }

        /**
         * 读取已初始化的分页配置。
         *
         * @return 每页记录数
         */
        @Override
        public int pageSize() {
            return pageSize;
        }
    }

    /** 独立的持有类借助 JVM 类初始化机制完成延迟创建和安全发布。 */
    private static final class Holder {
        // 只在 Holder 初始化时执行一次构造，多个调用线程无需自行协调。
        private static final Config INSTANCE = new Config();
    }

    /** 枚举单例。枚举类型初始化时创建唯一常量。适合实例固定且需要保持序列化前后身份一致的配置。 */
    enum EnumConfig implements PageConfig {
        // 枚举由 JVM 管理常量的创建，直接通过 EnumConfig.INSTANCE 访问。
        INSTANCE;

        // 每页记录数在构造时确定，之后不再修改。
        private final int pageSize;

        // 构造入口仅供枚举常量使用，调用者无法自行创建配置。
        private EnumConfig() {
            pageSize = 20;
        }

        /**
         * 读取已初始化的分页配置。
         *
         * @return 每页记录数
         */
        @Override
        public int pageSize() {
            return pageSize;
        }
    }

    // 对同一实现调用两次获取入口，使用引用比较排除仅仅配置内容相等的情况。
    private static void demonstrate(String name, Supplier<PageConfig> source) {
        PageConfig first = source.get();
        PageConfig second = source.get();
        System.out.println(name + "，每页条数：" + first.pageSize() + "，同一实例：" + (first == second));
    }

    /**
     * 对照五种线程安全的单例获取方式，每种实现都独立检查实例身份。
     *
     * @param args 命令行参数，本示例无需传参
     */
    public static void main(String[] args) {
        demonstrate("饿汉式（静态常量）", EagerConfig::instance);
        demonstrate("懒汉式（同步方法）", SynchronizedConfig::instance);
        demonstrate("双重检查锁（DCL）", DoubleCheckedConfig::instance);
        demonstrate("静态持有类", Config::instance);
        demonstrate("枚举单例", () -> EnumConfig.INSTANCE);
    }
}

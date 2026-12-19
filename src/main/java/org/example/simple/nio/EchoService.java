package org.example.simple.nio;

import java.io.Closeable;
import java.io.IOException;
import java.net.InetSocketAddress;

/**
 * 四种服务的共同约定。构造成功即已监听，调用方负责关闭实例。
 */
public interface EchoService extends AutoCloseable {
    /**
     * 获取服务端实际绑定的端口。
     *
     * @return 监听端口，指定端口 0 时由操作系统分配
     */
    int port();

    /**
     * 停止接入，释放连接并等待后台线程退出。允许重复调用。
     */
    @Override
    void close();

    /**
     * 解析服务端和客户端共用的网络地址。
     *
     * @param args 命令行参数，前两项为主机和端口，默认主机为 127.0.0.1
     * @param defaultPort 省略端口时使用的模型默认端口
     * @return 解析后的套接字地址
     * @throws IllegalArgumentException 端口不是整数或超出有效范围
     */
    static InetSocketAddress address(String[] args, int defaultPort) {
        String host = args.length > 0 ? args[0] : "127.0.0.1";
        int port = args.length > 1 ? Integer.parseInt(args[1]) : defaultPort;
        return new InetSocketAddress(host, port);
    }

    /**
     * 命令行启动时，非守护线程维持进程运行，终止信号触发统一清理。
     */
    default void announce() {
        Runtime.getRuntime().addShutdownHook(new Thread(this::close, "echo-shutdown"));
        System.out.println(getClass().getName() + " 已启动，监听端口 " + port());
    }

    /**
     * 关闭单项资源，关闭失败时记录错误并继续清理其他资源。
     *
     * @param resource 待关闭的套接字、通道或选择器
     */
    static void release(Closeable resource) {
        try {
            resource.close();
        } catch (IOException failure) {
            System.err.println("资源关闭失败：" + failure.getMessage());
        }
    }

    /**
     * 等待目标线程退出，返回时恢复调用者原有或等待期间收到的中断标志。
     *
     * @param thread 需要等待的后台线程
     */
    static void await(Thread thread) {
        boolean interrupted = false;
        while (thread.isAlive()) {
            try {
                thread.join();
            } catch (InterruptedException exception) {
                interrupted = true;
            }
        }
        if (interrupted) {
            Thread.currentThread().interrupt();
        }
    }
}

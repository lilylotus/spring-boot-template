package org.example.simple.nio.reactor.thread;

import org.example.simple.nio.EchoService;
import org.example.simple.nio.reactor.Reactor;
import org.example.simple.nio.reactor.ReactorExecutors;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.concurrent.ExecutorService;

/**
 * 单 Reactor 加工作池（参考第 19～24 页）。一个事件线程负责所有网络操作，计算交给工作线程。
 * 每个连接处理期间暂停读取，工作结果通过任务队列送回原事件线程，避免响应乱序。
 */
public final class EchoServer implements EchoService {
    // 同包客户端和服务端共用此端口，命令行参数可覆盖默认值。
    public static final int DEFAULT_PORT = 9003;

    private final Reactor reactor;
    // 当前 EchoServer 创建并关闭工作池，仅供本实例的 Reactor 提交任务。
    private final ExecutorService workers = ReactorExecutors.createWorkerPool(EchoServer.class);
    private final int port;

    /**
     * 启动单个 I/O 线程，并将回显处理交给本实例的工作池。
     *
     * @param address 监听地址，指定端口 0 时自动分配端口
     * @throws IOException 无法创建网络资源或绑定监听地址
     */
    public EchoServer(InetSocketAddress address) throws IOException {
        try {
            reactor = new Reactor("reactor.thread.EchoServer-io");
        } catch (IOException | RuntimeException | Error failure) {
            workers.close();
            throw failure;
        }
        try {
            port = reactor.listen(address, socket -> reactor.register(socket, workers));
            reactor.start();
        } catch (IOException | RuntimeException | Error failure) {
            close();
            throw failure;
        }
    }

    @Override
    public int port() {
        return port;
    }

    /**
     * 先停止事件循环，再等待本实例创建的工作池退出。
     */
    @Override
    public synchronized void close() {
        reactor.close();
        workers.close();
    }

    /**
     * 启动服务并注册进程退出时的清理操作。
     *
     * @param args 依次为监听主机和端口，均可省略
     * @throws IOException 服务启动失败
     */
    public static void main(String[] args) throws IOException {
        new EchoServer(EchoService.address(args, DEFAULT_PORT)).announce();
    }
}

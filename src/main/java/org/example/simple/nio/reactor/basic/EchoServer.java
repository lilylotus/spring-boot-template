package org.example.simple.nio.reactor.basic;

import org.example.simple.nio.EchoService;
import org.example.simple.nio.reactor.Reactor;

import java.io.IOException;
import java.net.InetSocketAddress;

/**
 * 单线程 Reactor（参考第 11 页）。接入、注册、读写和回显全部由同一个事件线程完成。
 */
public final class EchoServer implements EchoService {
    // 同包客户端和服务端共用此端口，命令行参数可覆盖默认值。
    public static final int DEFAULT_PORT = 9002;

    private final Reactor reactor;
    private final int port;

    /**
     * 启动由一个事件线程负责接入和回显的服务。
     *
     * @param address 监听地址，指定端口 0 时自动分配端口
     * @throws IOException 无法创建网络资源或绑定监听地址
     */
    public EchoServer(InetSocketAddress address) throws IOException {
        reactor = new Reactor("reactor.basic.EchoServer-io");
        try {
            // 不传工作池，Handler 在当前事件线程直接回写。
            port = reactor.listen(address, socket -> reactor.register(socket, null));
            reactor.start();
        } catch (IOException | RuntimeException | Error failure) {
            reactor.close();
            throw failure;
        }
    }

    @Override
    public int port() {
        return port;
    }

    /**
     * 停止事件循环，释放监听通道和所有客户端连接。
     */
    @Override
    public void close() {
        reactor.close();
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

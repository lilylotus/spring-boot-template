package org.example.simple.nio.reactor.multiple;

import org.example.simple.nio.EchoService;
import org.example.simple.nio.reactor.Reactor;
import org.example.simple.nio.reactor.ReactorExecutors;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.channels.SocketChannel;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;

/**
 * 主从 Reactor（参考第 25、26 页）。主线程只接入并轮询分配，两个子线程各自管理独立的选择器。
 * 连接一经分配就不再迁移，工作线程通过所属子 Reactor 的任务队列交还结果。
 */
public final class EchoServer implements EchoService {
    // 同包客户端和服务端共用此端口，命令行参数可覆盖默认值。
    public static final int DEFAULT_PORT = 9004;

    private final Reactor mainReactor;
    // 当前 EchoServer 创建并关闭工作池，两个子 Reactor 共用该池。
    private final ExecutorService workers = ReactorExecutors.createWorkerPool(EchoServer.class);
    private final int port;
    private final List<Reactor> children = new ArrayList<>();
    private int next;

    /**
     * 启动两个子 Reactor 和负责分配连接的主 Reactor。
     *
     * @param address 监听地址，指定端口 0 时自动分配端口
     * @throws IOException 无法创建网络资源或绑定监听地址
     */
    public EchoServer(InetSocketAddress address) throws IOException {
        try {
            mainReactor = new Reactor("reactor.multiple.EchoServer-main");
        } catch (IOException | RuntimeException | Error failure) {
            workers.close();
            throw failure;
        }
        try {
            port = mainReactor.listen(address, this::distribute);
            for (int index = 0; index < 2; index++) {
                Reactor child = new Reactor("reactor.multiple.EchoServer-sub-" + index);
                children.add(child);
                child.start();
            }
            // 所有子线程都能接收注册任务后，主线程才开始分配新连接。
            mainReactor.start();
        } catch (IOException | RuntimeException | Error failure) {
            close();
            throw failure;
        }
    }

    // 由主 Reactor 轮询选择子 Reactor，游标只在主线程中更新。
    private void distribute(SocketChannel socket) {
        Reactor child = children.get(next);
        next = (next + 1) % children.size();
        child.register(socket, workers);
    }

    @Override
    public int port() {
        return port;
    }

    /**
     * 依次停止主 Reactor、子 Reactor 和本实例创建的工作池。
     */
    @Override
    public synchronized void close() {
        mainReactor.close();
        children.forEach(Reactor::close);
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

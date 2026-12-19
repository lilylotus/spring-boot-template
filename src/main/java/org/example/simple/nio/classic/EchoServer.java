package org.example.simple.nio.classic;

import org.example.simple.nio.EchoService;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 经典服务模型（参考第 4、5 页）。接入线程只做 accept，每个连接拥有独立的平台线程。
 * 空闲客户端会一直占着线程，但它的阻塞读取不会拖住其他客户端。
 */
public final class EchoServer implements EchoService {
    // 同包客户端和服务端共用此端口，命令行参数可覆盖默认值。
    public static final int DEFAULT_PORT = 9001;

    private final ServerSocket listener;
    private final Thread acceptor;
    private final Map<Socket, Thread> connections = new ConcurrentHashMap<>();

    /**
     * 绑定监听地址并启动阻塞接入线程。
     *
     * @param address 监听地址，指定端口 0 时自动分配端口
     * @throws IOException 无法创建网络资源或绑定监听地址
     */
    public EchoServer(InetSocketAddress address) throws IOException {
        listener = new ServerSocket();
        try {
            listener.bind(address);
            acceptor = Thread.ofPlatform().name("classic-accept-" + port()).start(this::accept);
        } catch (IOException | RuntimeException | Error failure) {
            EchoService.release(listener);
            throw failure;
        }
    }

    // 在接入线程循环等待连接，为每个新连接启动独立的处理线程。
    private void accept() {
        while (!listener.isClosed()) {
            try {
                Socket socket = listener.accept();
                String name = "classic-handler-" + port() + "-" + socket.getPort();
                Thread handler = Thread.ofPlatform().name(name).unstarted(() -> handle(socket));
                // 先登记再启动，避免短连接在登记前已经完成清理。
                connections.put(socket, handler);
                handler.start();
            } catch (IOException failure) {
                if (!listener.isClosed()) {
                    System.err.println("接入失败：" + failure.getMessage());
                    EchoService.release(listener);
                }
            }
        }
    }

    // 在连接专属线程中持续回显，连接结束时从活动连接表移除。
    private void handle(Socket socket) {
        try (socket) {
            var input = socket.getInputStream();
            var output = socket.getOutputStream();
            byte[] block = new byte[8192];
            int count;
            // TCP 没有消息边界。只写本次读到的有效区间，遇到对端半关闭时退出。
            while ((count = input.read(block)) != -1) {
                output.write(block, 0, count);
            }
        } catch (IOException failure) {
            if (!listener.isClosed()) {
                System.err.println("连接中断：" + failure.getMessage());
            }
        } finally {
            connections.remove(socket);
        }
    }

    @Override
    public int port() {
        return listener.getLocalPort();
    }

    /**
     * 停止接入，关闭活动连接并等待连接处理线程退出。
     */
    @Override
    public synchronized void close() {
        // 关闭监听套接字解除 accept 阻塞。等接入线程退出后，连接表只会减少。
        EchoService.release(listener);
        EchoService.await(acceptor);
        // 先关闭所有连接以解除阻塞读写，再等待各个处理线程结束。
        var active = Map.copyOf(connections);
        active.keySet().forEach(EchoService::release);
        active.values().forEach(EchoService::await);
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

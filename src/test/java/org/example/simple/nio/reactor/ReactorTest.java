package org.example.simple.nio.reactor;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketException;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 验证事件线程在任务拒绝和跨线程回调期间的连接管理行为。
 */
@Timeout(10)
class ReactorTest {
    private static final InetSocketAddress LOCAL = new InetSocketAddress("127.0.0.1", 0);

    // 建立测试连接并写入一个字节，触发一次读事件。
    private static Socket connect(int port) throws IOException {
        Socket socket = new Socket(LOCAL.getAddress(), port);
        socket.setSoTimeout(3000);
        socket.getOutputStream().write(77);
        return socket;
    }

    // 验证工作池拒绝任务后，事件线程仍能处理下一条连接。
    @Test
    void closesOnlyRejectedConnection() throws IOException {
        AtomicBoolean reject = new AtomicBoolean(true);
        try (Reactor reactor = new Reactor("test-io")) {
            int port = reactor.listen(LOCAL, socket -> reactor.register(socket, task -> {
                // 模拟第一次提交恰遇队列满，避免依赖真实线程池的调度时机。
                if (reject.getAndSet(false)) {
                    throw new RejectedExecutionException();
                }
                task.run();
            }));
            reactor.start();
            try (Socket rejected = connect(port)) {
                try {
                    assertEquals(-1, rejected.getInputStream().read());
                } catch (SocketException reset) {
                    // 部分系统会将连接关闭报告为复位。
                    assertFalse(reject.get());
                }
            }
            try (Socket accepted = connect(port)) {
                assertEquals(77, accepted.getInputStream().read());
            }
        }
    }

    // 验证响应回到原来的子 Reactor，并且关闭后到达的结果不会重新启用通道。
    @Test
    void routesCompletionToOriginalChildAndDropsLateResults() throws Exception {
        var tasks = new ArrayBlockingQueue<Runnable>(2);
        var owners = new ArrayBlockingQueue<String>(2);
        try (Reactor child = new Reactor("test-child"); Reactor main = new Reactor("test-main")) {
            int port = main.listen(LOCAL, socket -> child.register(socket, task -> {
                owners.add(Thread.currentThread().getName());
                tasks.add(task);
            }));
            child.start();
            main.start();
            try (Socket client = connect(port)) {
                // 测试线程扮演工作线程，精确控制完成时间。第二次读取应仍由同一个子 Reactor 处理。
                assertEquals("test-child", owners.poll(3, TimeUnit.SECONDS));
                tasks.take().run();
                assertEquals(77, client.getInputStream().read());
                client.getOutputStream().write(12);
                assertEquals("test-child", owners.poll(3, TimeUnit.SECONDS));
                Runnable late = tasks.take();
                main.close();
                child.close();
                late.run();
                assertEquals(-1, client.getInputStream().read());
            }
        }
    }
}

package org.example.simple.nio.reactor;

import org.example.simple.nio.EchoService;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.channels.SelectionKey;
import java.nio.channels.Selector;
import java.nio.channels.ServerSocketChannel;
import java.nio.channels.SocketChannel;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.function.Consumer;

/**
 * 一个 Reactor 对应一个 Selector 和一个事件线程（参考第 13～16 页）。
 * 监听键附加接入逻辑，普通连接键附加 Handler。只有所属事件线程操作已注册的连接。
 */
public final class Reactor implements AutoCloseable {
    /**
     * 选择键上的事件回调，分别由接入逻辑和连接处理器实现。
     */
    @FunctionalInterface
    interface Event {
        // 通道操作失败时交由事件循环统一处理。
        void handle() throws IOException;
    }

    private final Selector selector;
    private final Thread thread;
    private final ConcurrentLinkedQueue<Runnable> pending = new ConcurrentLinkedQueue<>();
    private volatile boolean stopping;

    /**
     * 创建独立的选择器和待启动的事件线程。
     *
     * @param name 事件线程名，用于区分接入线程与各个读写线程
     * @throws IOException 无法打开选择器
     */
    public Reactor(String name) throws IOException {
        thread = Thread.ofPlatform().name(name).unstarted(this::run);
        selector = Selector.open();
    }

    /**
     * 在事件线程启动前绑定监听地址并注册接入事件。
     *
     * @param address 监听地址，端口 0 表示自动分配
     * @param acceptor 接收新通道并决定将其交给哪个 Reactor 的回调
     * @return 实际绑定的端口
     * @throws IOException 打开、绑定或注册监听通道失败
     */
    public int listen(InetSocketAddress address, Consumer<SocketChannel> acceptor) throws IOException {
        ServerSocketChannel listener = ServerSocketChannel.open();
        try {
            listener.configureBlocking(false);
            listener.bind(address);
            Event accept = () -> {
                SocketChannel socket = listener.accept();
                // 就绪通知与实际调用之间连接可能已撤销。
                if (socket != null) {
                    acceptor.accept(socket);
                }
            };
            listener.register(selector, SelectionKey.OP_ACCEPT, accept);
            return ((InetSocketAddress) listener.getLocalAddress()).getPort();
        } catch (IOException | RuntimeException | Error failure) {
            EchoService.release(listener);
            throw failure;
        }
    }

    /**
     * 启动事件循环。应在完成初始化后调用一次。
     *
     * @throws IllegalThreadStateException 事件线程已经启动过
     */
    public void start() {
        thread.start();
    }

    /**
     * 将新连接交给当前 Reactor，后续读写由其事件线程负责。
     *
     * @param socket 已接入的客户端通道，注册失败时由本方法关闭
     * @param workers 业务执行器，传入 {@code null} 时直接在事件线程处理
     */
    public void register(SocketChannel socket, Executor workers) {
        // 主 Reactor 只转交通道，实际注册操作由目标子 Reactor 执行。
        if (Thread.currentThread() != thread) {
            if (!submit(() -> register(socket, workers))) {
                EchoService.release(socket);
            }
            return;
        }
        if (stopping) {
            EchoService.release(socket);
            return;
        }
        try {
            socket.configureBlocking(false);
            SelectionKey key = socket.register(selector, SelectionKey.OP_READ);
            key.attach(new Handler(this, key, socket, workers));
        } catch (IOException failure) {
            EchoService.release(socket);
        }
    }

    // 向事件线程提交任务。返回 false 表示已停止接收任务，相关资源由提交方清理。
    synchronized boolean submit(Runnable task) {
        if (stopping) {
            return false;
        }
        // 先入队再唤醒，避免选择器醒来后看不到任务而再次阻塞。
        pending.add(task);
        selector.wakeup();
        return true;
    }

    // 在事件线程中处理跨线程任务，随后分发本轮就绪事件。
    private void run() {
        try {
            while (!stopping) {
                selector.select();
                drain();
                var keys = selector.selectedKeys().iterator();
                while (keys.hasNext() && !stopping) {
                    SelectionKey key = keys.next();
                    // 只移除本轮就绪记录，通道仍注册在选择器上。
                    keys.remove();
                    if (!key.isValid()) {
                        continue;
                    }
                    try {
                        ((Event) key.attachment()).handle();
                    } catch (IOException | RejectedExecutionException failure) {
                        // 连接复位或工作池已满时，只关闭本次分发涉及的通道。
                        EchoService.release(key.channel());
                        if (key.channel() instanceof ServerSocketChannel) {
                            throw failure;
                        }
                    }
                }
            }
        } catch (IOException | RejectedExecutionException failure) {
            System.err.println("事件循环退出：" + failure.getMessage());
        } finally {
            stop();
            cleanup();
        }
    }

    // 依次执行待注册连接和工作线程提交的回调，直到队列为空。
    private void drain() {
        Runnable task;
        while ((task = pending.poll()) != null) {
            task.run();
        }
    }

    // 与任务提交共用同一把锁，停止接收新任务并唤醒选择器。
    private synchronized void stop() {
        stopping = true;
        selector.wakeup();
    }

    // 回收待注册连接、已注册通道和选择器。
    private void cleanup() {
        // 停止后不再接受新任务。最后一批待注册连接会在 register 中直接关闭。
        drain();
        for (SelectionKey key : selector.keys()) {
            EchoService.release(key.channel());
        }
        EchoService.release(selector);
    }

    /**
     * 请求停止并等待事件线程退出。应从事件线程之外调用。
     */
    @Override
    public void close() {
        stop();
        // 启动失败时没有事件线程执行 finally，由关闭方直接清理。
        if (thread.getState() == Thread.State.NEW && selector.isOpen()) {
            cleanup();
        } else {
            EchoService.await(thread);
        }
    }
}

package org.example.simple.gc;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/**
 * 将单次请求负载暴露为 HTTP 压测接口，负责监听端口、限制处理并发和回收服务资源。
 * 外部客户端负责控制预热与采样阶段，并统计包含网络和排队时间的端到端延迟。
 */
final class GcProbeHttpServer implements AutoCloseable {

    private static final String WORKLOAD_PATH = "/gc/workload";
    private static final int QUEUE_SLOTS_PER_THREAD = 4;

    private final HttpServer server;
    private final ThreadPoolExecutor workers;
    private final int queueCapacity;
    private boolean closed;

    /** 接管已绑定的服务端，并为该实例创建独立的请求工作池。 */
    private GcProbeHttpServer(HttpServer server, int threads) {
        this.server = server;
        this.workers = newWorkerPool(threads);
        this.queueCapacity = workers.getQueue().remainingCapacity();
    }

    /**
     * 绑定监听地址和端口，安装请求处理器并启动服务。
     *
     * @param options 已校验的 HTTP 配置
     * @return 已启动的服务实例，由调用方负责关闭
     * @throws IOException 当监听地址或端口无法绑定时抛出
     */
    static GcProbeHttpServer start(GcProbeOptions options) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress(options.host(), options.port()), 0);
        GcProbeHttpServer probe = new GcProbeHttpServer(server, options.threads());
        try {
            AtomicInteger workerIndex = new AtomicInteger();
            // 随机序列和响应缓存归工作线程所有，避免不同请求争用一份可变负载状态。
            ThreadLocal<GcRequestWorkload> workloads = ThreadLocal.withInitial(() ->
                    new GcRequestWorkload(options.maxBufferBytes(), options.seed() + workerIndex.getAndIncrement()));
            server.createContext("/", exchange -> handle(exchange, workloads));
            server.setExecutor(probe.workers);
            server.start();
            return probe;
        } catch (RuntimeException e) {
            probe.close();
            throw e;
        }
    }

    /** 创建固定大小工作池，等待队列用完时直接拒绝新任务。 */
    static ThreadPoolExecutor newWorkerPool(int threads) {
        return new ThreadPoolExecutor(threads, threads, 0, TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(threads * QUEUE_SLOTS_PER_THREAD),
                Thread.ofPlatform().name("gc-probe-http-", 0).factory(),
                new ThreadPoolExecutor.AbortPolicy());
    }

    /** 校验路径和方法，有效调用执行一次模拟请求并返回文本校验值。 */
    private static void handle(HttpExchange exchange, ThreadLocal<GcRequestWorkload> workloads) throws IOException {
        try (exchange) {
            if (!WORKLOAD_PATH.equals(exchange.getRequestURI().getRawPath())) {
                exchange.sendResponseHeaders(404, -1);
                return;
            }
            if (!"GET".equals(exchange.getRequestMethod())) {
                exchange.getResponseHeaders().set("Allow", "GET");
                exchange.sendResponseHeaders(405, -1);
                return;
            }
            byte[] body = (workloads.get().processRequest() + "\n").getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "text/plain; charset=utf-8");
            // 避免客户端或代理复用此前响应，让压测调用实际到达负载端点。
            exchange.getResponseHeaders().set("Cache-Control", "no-store");
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
        }
    }

    /** 返回实际监听端口，包括系统自动分配的端口。 */
    int port() {
        return server.getAddress().getPort();
    }

    /** 返回配置的等待队列总容量。 */
    int queueCapacity() {
        return queueCapacity;
    }

    /** 停止监听并等待工作线程退出，重复调用时直接返回。 */
    @Override
    public synchronized void close() {
        if (closed) {
            return;
        }
        closed = true;
        try {
            server.stop(0);
        } finally {
            // 停止接收请求后取消排队任务，线程退出时释放各自持有的响应缓存。
            workers.shutdownNow();
            workers.close();
        }
    }
}

package org.example.simple.gc;

import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

import com.sun.net.httpserver.HttpServer;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 使用本机临时端口验证 HTTP 压测接口、工作池容量和关闭行为。 */
class GcProbeHttpServerTest {

    /** 验证并发调用返回校验值，并按路径和方法区分拒绝响应。 */
    @Test
    void handlesConcurrentRequestsAndRejectsOtherPathsAndMethods() throws Exception {
        var options = GcProbeOptions.parse(new String[]{"--mode=http", "--port=0"});
        try (var server = GcProbeHttpServer.start(options);
                var client = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build()) {
            String base = "http://127.0.0.1:" + server.port();
            HttpRequest workload = request(base + "/gc/workload").GET().build();
            var responses = IntStream.range(0, 8)
                    .mapToObj(index -> client.sendAsync(workload, HttpResponse.BodyHandlers.ofString()))
                    .toList();
            for (var future : responses) {
                var response = future.get(10, TimeUnit.SECONDS);
                assertEquals(200, response.statusCode());
                assertDoesNotThrow(() -> Integer.parseInt(response.body().strip()));
            }
            var wrongPath = request(base + "/gc/workload/extra").GET().build();
            assertEquals(404, client.send(wrongPath, HttpResponse.BodyHandlers.discarding()).statusCode());
            var wrongMethod = request(base + "/gc/workload").POST(HttpRequest.BodyPublishers.noBody()).build();
            var rejected = client.send(wrongMethod, HttpResponse.BodyHandlers.discarding());
            assertEquals(405, rejected.statusCode());
            assertEquals("GET", rejected.headers().firstValue("Allow").orElseThrow());
        }
    }

    /** 在工作线程繁忙时填满队列，验证新增任务会被拒绝。 */
    @Test
    void rejectsTasksAfterFillingTheWaitingQueue() throws Exception {
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        try (var workers = GcProbeHttpServer.newWorkerPool(1)) {
            workers.submit(() -> {
                started.countDown();
                release.await();
                return null;
            });
            try {
                // 用闩锁占住唯一工作线程，确保断言期间排队任务不会被提前取走。
                assertTrue(started.await(5, TimeUnit.SECONDS));
                for (int index = 0; index < 4; index++) {
                    workers.submit(() -> {});
                }
                assertEquals(4, workers.getQueue().size());
                assertThrows(RejectedExecutionException.class, () -> workers.submit(() -> {}));
                assertEquals(1, workers.getPoolSize());
            } finally {
                release.countDown();
            }
        }
    }

    /** 重复关闭后重新绑定同一端口，验证监听资源已经释放。 */
    @Test
    void releasesThePortOnRepeatedClose() throws Exception {
        var options = GcProbeOptions.parse(new String[]{"--mode=http", "--port=0"});
        int port;
        try (var server = GcProbeHttpServer.start(options)) {
            port = server.port();
            server.close();
        }
        HttpServer replacement = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 0);
        replacement.start();
        replacement.stop(0);
    }

    /** 为本地请求设置超时，避免服务异常时测试无限等待。 */
    private static HttpRequest.Builder request(String url) {
        return HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(5));
    }
}

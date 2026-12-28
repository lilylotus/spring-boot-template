package org.example.simple.http;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.lang.reflect.Modifier;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * HTTP 客户端请求、响应、编码和超时集成测试。
 */
class HttpClientsTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @TempDir
    Path temporaryDirectory;

    private HttpServer server;
    private ExecutorService serverWorkers;
    private Thread clientEvictor;
    private String baseUrl;
    private final Set<Integer> remotePorts = ConcurrentHashMap.newKeySet();
    private CountDownLatch blockingRequestStarted;
    private CountDownLatch releaseBlockingRequest;

    @BeforeEach
    void startServer() throws IOException {
        remotePorts.clear();
        blockingRequestStarted = new CountDownLatch(1);
        releaseBlockingRequest = new CountDownLatch(1);
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        // 阻塞端点与后续的正常请求需要同时由服务端处理。
        serverWorkers = Executors.newVirtualThreadPerTaskExecutor();
        server.setExecutor(serverWorkers);
        server.createContext("/echo", this::echo);
        server.createContext("/status", exchange -> respond(exchange, 422, "处理失败"));
        server.createContext("/empty", exchange -> {
            exchange.sendResponseHeaders(204, -1);
            exchange.close();
        });
        server.createContext("/json", exchange -> respond(exchange, 200, "[{\"name\":\"测试\"}]"));
        server.createContext("/invalid-json", exchange -> respond(exchange, 200, "{错误"));
        server.createContext("/delay", exchange -> {
            try {
                Thread.sleep(250);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
            }
            respond(exchange, 200, "完成");
        });
        server.createContext("/blocking", exchange -> {
            remotePorts.add(exchange.getRemoteAddress().getPort());
            blockingRequestStarted.countDown();
            try {
                releaseBlockingRequest.await();
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
            }
            respond(exchange, 200, "解除阻塞");
        });
        server.start();
        baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
        clientEvictor = configureAndFindEvictor(HttpClientConfig.defaults());
    }

    @AfterEach
    void closeResources() {
        releaseBlockingRequest.countDown();
        HttpClients.shutdown();
        if (server != null) {
            server.stop(0);
        }
        if (serverWorkers != null) {
            serverWorkers.close();
        }
    }

    @Test
    void sendsSupportedMethodsHeadersAndEncodedQueryParameters() {
        for (HttpMethod method : HttpMethod.values()) {
            HttpRequestData.Builder builder = switch (method) {
                case GET -> HttpRequestData.get(baseUrl + "/echo?existing=1");
                case POST -> HttpRequestData.post(baseUrl + "/echo?existing=1");
                case PUT -> HttpRequestData.put(baseUrl + "/echo?existing=1");
                case DELETE -> HttpRequestData.delete(baseUrl + "/echo?existing=1");
            };
            HttpResponseData response = HttpClients.execute(builder
                .header("X-Test", "header-value")
                .queryParameter("名称", "中文 值")
                .build());

            String text = response.bodyAsString();
            assertTrue(text.contains("\"method\":\"" + method + "\""));
            assertTrue(text.contains("existing=1"));
            assertTrue(text.contains("%E5%90%8D%E7%A7%B0"));
            assertTrue(text.contains("%E4%B8%AD%E6%96%87%20%E5%80%BC"));
            assertTrue(text.contains("header-value"));
        }
        assertEquals(1, remotePorts.size());
    }

    @Test
    void convenienceMethodsAreStaticAndSendRequestsWithoutClientInstance() throws Exception {
        assertTrue(Modifier.isPrivate(HttpClients.class.getDeclaredConstructor().getModifiers()));
        assertTrue(Modifier.isStatic(HttpClients.class.getMethod("get", String.class).getModifiers()));
        assertTrue(Modifier.isStatic(
            HttpClients.class.getMethod("post", String.class, HttpRequestBody.class).getModifiers()));
        assertTrue(Modifier.isStatic(
            HttpClients.class.getMethod("put", String.class, HttpRequestBody.class).getModifiers()));
        assertTrue(Modifier.isStatic(HttpClients.class.getMethod("delete", String.class).getModifiers()));

        assertTrue(HttpClients.get(baseUrl + "/echo").bodyAsString().contains("\"method\":\"GET\""));
        assertTrue(HttpClients.post(
            baseUrl + "/echo",
            new JsonRequestBody(Map.of("value", 1))).bodyAsString().contains("\"method\":\"POST\""));
        assertTrue(HttpClients.put(
            baseUrl + "/echo",
            new JsonRequestBody(Map.of("value", 1))).bodyAsString().contains("\"method\":\"PUT\""));
        assertTrue(HttpClients.delete(baseUrl + "/echo").bodyAsString().contains("\"method\":\"DELETE\""));
    }

    @Test
    void sendsJsonAndUrlEncodedFormBodies() {
        HttpResponseData jsonResponse = HttpClients.post(
            baseUrl + "/echo",
            new JsonRequestBody(Map.of("name", "测试")));
        HttpResponseData formResponse = HttpClients.post(
            baseUrl + "/echo",
            FormRequestBody.of(Map.of("名称", "中文 值")));

        assertTrue(jsonResponse.bodyAsString().contains("application/json"));
        assertTrue(jsonResponse.bodyAsString().contains("{\\\"name\\\":\\\"测试\\\"}"));
        assertTrue(formResponse.bodyAsString().contains("application/x-www-form-urlencoded"));
        assertTrue(formResponse.bodyAsString().contains("%E5%90%8D%E7%A7%B0=%E4%B8%AD%E6%96%87+%E5%80%BC"));
    }

    @Test
    void testFileUpload() throws FileNotFoundException {
        String url = "http://127.0.0.1:18888/bigfile/upload";
        //FileInputStream fis = new FileInputStream("C:\\Users\\Administrator\\Pictures\\star-face-img5.png");
        File filePng = new File("C:\\Users\\Administrator\\Pictures\\star-face-img5.png");
        Path path = filePng.toPath();
        Map<String, List<String>> param = Map.of("FLAG", List.of("HHH"));
        List<MultipartFilePart> file = List.of(MultipartFilePart.of("FILE", path, "application/octet-stream"));
        MultipartRequestBody body = new MultipartRequestBody(param, file);
        HttpResponseData post = HttpClients.post(url, body);
        System.out.println(post.bodyAsString());
    }

    @Test
    void sendsMultipartTextMultipleFilesAndBinaryFile() throws Exception {
        Path firstFile = temporaryDirectory.resolve("甲.txt");
        Path secondFile = temporaryDirectory.resolve("乙.bin");
        java.nio.file.Files.writeString(firstFile, "文件甲", StandardCharsets.UTF_8);
        java.nio.file.Files.write(secondFile, new byte[] {0, 1, 2, 3});
        MultipartRequestBody multipart = new MultipartRequestBody(
            Map.of("description", List.of("中文文本")),
            List.of(
                MultipartFilePart.of("firstFile", firstFile, "text/plain; charset=UTF-8"),
                MultipartFilePart.of("secondFile", secondFile, "application/octet-stream")));

        HttpResponseData multipartResponse = HttpClients.post(baseUrl + "/echo", multipart);
        HttpResponseData binaryResponse = HttpClients.put(
            baseUrl + "/echo",
            new BinaryRequestBody(secondFile, "application/octet-stream"));

        String multipartText = multipartResponse.bodyAsString();
        assertTrue(multipartText.contains("multipart/form-data; charset=ISO-8859-1; boundary="));
        assertTrue(multipartText.contains("name=\\\"description\\\""));
        assertTrue(multipartText.contains("中文文本"));
        assertTrue(multipartText.contains("filename*=\\\"UTF-8''%E7%94%B2.txt\\\""));
        assertTrue(multipartText.contains("filename*=\\\"UTF-8''%E4%B9%99.bin\\\""));
        assertTrue(multipartText.contains("文件甲"));
        EchoResponse binaryEcho = objectMapper.readValue(binaryResponse.body(), EchoResponse.class);
        assertArrayEquals(new byte[] {0, 1, 2, 3}, binaryEcho.rawBodyBytes());
    }

    @Test
    void sendsMultipartFileFromInputStreamAndClosesItAfterward() {
        TrackingInputStream stream = new TrackingInputStream("流内容".getBytes(StandardCharsets.UTF_8));
        MultipartRequestBody multipart = new MultipartRequestBody(
            Map.of(),
            List.of(),
            List.of(new MultipartStreamPart("file", stream, "stream.txt", "text/plain; charset=UTF-8")));

        HttpResponseData response = HttpClients.post(baseUrl + "/echo", multipart);

        assertTrue(response.bodyAsString().contains("流内容"));
        assertTrue(response.bodyAsString().contains("filename=\\\"stream.txt\\\""));
        assertTrue(stream.closed());
    }

    @Test
    void closesStreamPartInputStreamEvenWhenRequestFails() {
        TrackingInputStream stream = new TrackingInputStream("内容".getBytes(StandardCharsets.UTF_8));
        MultipartRequestBody multipart = new MultipartRequestBody(
            Map.of(),
            List.of(),
            List.of(new MultipartStreamPart("file", stream, "file.bin", "application/octet-stream")));

        assertThrows(HttpClientException.class, () -> HttpClients.post(baseUrl + "/status", multipart));

        assertTrue(stream.closed());
    }

    @Test
    void returnsRawSuccessAndMapsNonSuccessResponse() {
        HttpResponseData empty = HttpClients.get(baseUrl + "/empty");
        HttpClientException exception = assertThrows(
            HttpClientException.class,
            () -> HttpClients.get(baseUrl + "/status"));

        assertEquals(204, empty.statusCode());
        assertArrayEquals(new byte[0], empty.body());
        assertEquals(HttpErrorType.HTTP_STATUS, exception.getErrorType());
        HttpResponseData errorResponse = exception.getResponse().orElseThrow();
        assertEquals(422, errorResponse.statusCode());
        assertEquals("处理失败", errorResponse.bodyAsString());
    }

    @Test
    void convertsJsonToOrdinaryAndGenericTypes() {
        HttpRequestData request = HttpRequestData.get(baseUrl + "/json").build();

        SamplePayload[] array = HttpClients.executeJson(request, SamplePayload[].class);
        List<SamplePayload> list = HttpClients.executeJson(request, new TypeReference<List<SamplePayload>>() {
        });
        HttpClientException exception = assertThrows(
            HttpClientException.class,
            () -> HttpClients.executeJson(
                HttpRequestData.get(baseUrl + "/invalid-json").build(),
                SamplePayload.class));

        assertEquals("测试", array[0].name());
        assertEquals("测试", list.getFirst().name());
        assertEquals(HttpErrorType.JSON_CONVERSION, exception.getErrorType());
        assertTrue(exception.getCause() instanceof RuntimeException);
    }

    @Test
    void responseTimeoutOverridesDefaultWithoutChangingFollowingRequests() {
        HttpClients.configure(HttpClientConfig.builder()
            .connectTimeout(Duration.ofSeconds(2))
            .responseTimeout(Duration.ofMillis(100))
            .build());
        HttpRequestData defaultRequest = HttpRequestData.get(baseUrl + "/delay").build();
        HttpRequestData overrideRequest = HttpRequestData.get(baseUrl + "/delay")
            .timeout(Duration.ofSeconds(1))
            .build();

        HttpClientException firstTimeout = assertThrows(
            HttpClientException.class,
            () -> HttpClients.execute(defaultRequest));
        assertEquals("完成", HttpClients.execute(overrideRequest).bodyAsString());
        HttpClientException nextTimeout = assertThrows(
            HttpClientException.class,
            () -> HttpClients.execute(defaultRequest));

        assertEquals(HttpErrorType.TIMEOUT, firstTimeout.getErrorType());
        assertEquals(HttpErrorType.TIMEOUT, nextTimeout.getErrorType());
    }

    @Test
    void requestConfigKeepsConnectionAndResponseTimeoutsSeparate() {
        RequestConfig requestConfig = HttpClients.createRequestConfig(
            Duration.ofMillis(125),
            Duration.ofMillis(875));

        assertEquals(125, requestConfig.getConnectionRequestTimeout().toMilliseconds());
        assertEquals(875, requestConfig.getResponseTimeout().toMilliseconds());
    }

    @Test
    void connectionManagerUsesConfiguredCapacityLimits() {
        HttpConnectionPoolConfig poolConfig = HttpConnectionPoolConfig.builder()
            .maxTotalConnections(7)
            .maxConnectionsPerRoute(3)
            .connectionTimeToLive(Duration.ofMinutes(2))
            .validateAfterInactivity(Duration.ofSeconds(2))
            .idleEvictionTimeout(Duration.ofSeconds(20))
            .build();
        HttpClientConfig config = HttpClientConfig.builder()
            .connectionPoolConfig(poolConfig)
            .build();

        try (PoolingHttpClientConnectionManager manager = HttpClients.createConnectionManager(config)) {
            assertEquals(7, manager.getMaxTotal());
            assertEquals(3, manager.getDefaultMaxPerRoute());
        }
    }

    @Test
    void strictRouteLimitMakesWaitingRequestUseConnectTimeout() throws Exception {
        HttpConnectionPoolConfig poolConfig = HttpConnectionPoolConfig.builder()
            .maxTotalConnections(1)
            .maxConnectionsPerRoute(1)
            .build();
        HttpClients.configure(HttpClientConfig.builder()
            .connectTimeout(Duration.ofMillis(150))
            .responseTimeout(Duration.ofSeconds(2))
            .connectionPoolConfig(poolConfig)
            .build());
        CompletableFuture<HttpResponseData> activeRequest = CompletableFuture.supplyAsync(
            () -> HttpClients.get(baseUrl + "/blocking"));
        assertTrue(blockingRequestStarted.await(2, TimeUnit.SECONDS));

        try {
            HttpClientException exception = assertThrows(
                HttpClientException.class,
                () -> HttpClients.execute(HttpRequestData.get(baseUrl + "/echo")
                    .timeout(Duration.ofSeconds(1))
                    .build()));

            assertEquals(HttpErrorType.TIMEOUT, exception.getErrorType());
            assertEquals(1, remotePorts.size());
        } finally {
            releaseBlockingRequest.countDown();
        }
        assertEquals("解除阻塞", activeRequest.get(2, TimeUnit.SECONDS).bodyAsString());
    }

    @Test
    void expiredConnectionIsNotReused() throws Exception {
        HttpConnectionPoolConfig poolConfig = HttpConnectionPoolConfig.builder()
            .connectionTimeToLive(Duration.ofMillis(100))
            .validateAfterInactivity(Duration.ofMillis(50))
            .idleEvictionTimeout(Duration.ofSeconds(10))
            .build();
        HttpClients.configure(HttpClientConfig.builder()
            .connectionPoolConfig(poolConfig)
            .build());

        HttpClients.get(baseUrl + "/echo");
        int firstPort = remotePorts.iterator().next();
        Thread.sleep(200);
        HttpClients.get(baseUrl + "/echo");

        assertEquals(2, remotePorts.size());
        assertTrue(remotePorts.stream().anyMatch(port -> port != firstPort));
    }

    @Test
    void idleConnectionIsEvictedAndNotReused() throws Exception {
        HttpConnectionPoolConfig poolConfig = HttpConnectionPoolConfig.builder()
            .connectionTimeToLive(Duration.ofMinutes(1))
            .validateAfterInactivity(Duration.ofMillis(50))
            .idleEvictionTimeout(Duration.ofMillis(100))
            .build();
        HttpClients.configure(HttpClientConfig.builder()
            .connectionPoolConfig(poolConfig)
            .build());

        HttpClients.get(baseUrl + "/echo");
        int firstPort = remotePorts.iterator().next();
        Thread.sleep(1_500);
        HttpClients.get(baseUrl + "/echo");
        int secondPort = remotePorts.stream().filter(port -> port != firstPort).findFirst().orElse(firstPort);

        assertEquals(2, remotePorts.size());
        assertNotEquals(firstPort, secondPort);
    }

    /** 按实例检查回收线程，避免其他 HTTP 客户端影响计数。 */
    @Test
    void reconfigurationAndShutdownDoNotLeakIdleConnectionEvictor() throws Exception {
        Thread replacement = configureAndFindEvictor(HttpClientConfig.builder()
            .connectionPoolConfig(HttpConnectionPoolConfig.builder()
                .idleEvictionTimeout(Duration.ofSeconds(1))
                .build())
            .build());

        assertTrue(clientEvictor.join(Duration.ofSeconds(3)));
        HttpClients.shutdown();
        assertTrue(replacement.join(Duration.ofSeconds(3)));
    }

    @Test
    void shutdownIsIdempotentAndConfigureRestoresRequests() {
        HttpClients.shutdown();

        assertDoesNotThrow(HttpClients::shutdown);
        HttpClientException exception = assertThrows(
            HttpClientException.class,
            () -> HttpClients.get(baseUrl + "/echo"));
        assertEquals(HttpErrorType.CLIENT_CLOSED, exception.getErrorType());

        HttpClients.configure(HttpClientConfig.defaults());
        assertEquals(200, HttpClients.get(baseUrl + "/echo").statusCode());
    }

    @Test
    void invalidGlobalConfigurationDoesNotReplaceCurrentRuntime() {
        assertThrows(NullPointerException.class, () -> HttpClients.configure(null));
        assertThrows(
            IllegalArgumentException.class,
            () -> HttpClients.configure(HttpClientConfig.builder()
                .responseTimeout(Duration.ZERO)
                .build()));

        assertEquals(200, HttpClients.get(baseUrl + "/echo").statusCode());
    }

    /** 慢请求占用旧池的唯一连接时，新请求即可使用新池的连接。 */
    @Test
    void reconfigurationPublishesNewPoolBeforeActiveRequestCompletes() throws Exception {
        HttpClientConfig config = HttpClientConfig.builder()
            .connectionPoolConfig(HttpConnectionPoolConfig.builder()
                .maxTotalConnections(1)
                .maxConnectionsPerRoute(1)
                .build())
            .build();
        Thread previous = configureAndFindEvictor(config);
        HttpRequestData blocking = blockingRequest();
        CompletableFuture<HttpResponseData> request = CompletableFuture.supplyAsync(
            () -> HttpClients.execute(blocking));
        try {
            assertTrue(blockingRequestStarted.await(3, TimeUnit.SECONDS));
            CompletableFuture.runAsync(() -> HttpClients.configure(config)).get(3, TimeUnit.SECONDS);
            assertEquals(200, CompletableFuture.supplyAsync(() -> HttpClients.get(baseUrl + "/echo"))
                .get(3, TimeUnit.SECONDS).statusCode());
            assertFalse(request.isDone());
            assertTrue(previous.isAlive());
            assertEquals(2, remotePorts.size());
        } finally {
            releaseBlockingRequest.countDown();
        }
        assertEquals("解除阻塞", request.get(3, TimeUnit.SECONDS).bodyAsString());
        assertTrue(previous.join(Duration.ofSeconds(3)));
    }

    /** 关闭立即停止准入，旧请求转换失败后仍会触发旧池回收。 */
    @Test
    void shutdownRejectsNewRequestsAndDrainsFailedRequest() throws Exception {
        HttpRequestData blocking = blockingRequest();
        CompletableFuture<HttpErrorType> request = CompletableFuture.supplyAsync(
            () -> assertThrows(HttpClientException.class, () -> HttpClients.executeJson(blocking, SamplePayload.class))
                .getErrorType());
        try {
            assertTrue(blockingRequestStarted.await(3, TimeUnit.SECONDS));
            CompletableFuture.runAsync(HttpClients::shutdown).get(3, TimeUnit.SECONDS);
            HttpClientException rejected = assertThrows(HttpClientException.class,
                () -> HttpClients.get(baseUrl + "/echo"));
            assertEquals(HttpErrorType.CLIENT_CLOSED, rejected.getErrorType());
            assertFalse(request.isDone());
            assertTrue(clientEvictor.isAlive());
        } finally {
            releaseBlockingRequest.countDown();
        }
        assertEquals(HttpErrorType.JSON_CONVERSION, request.get(3, TimeUnit.SECONDS));
        assertTrue(clientEvictor.join(Duration.ofSeconds(3)));
    }

    /** 上传流关闭回调可同步切换或关闭客户端，外层请求仍能返回。 */
    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void uploadCloseCallbackCanChangeClientLifecycle(boolean configure) throws Exception {
        AtomicBoolean called = new AtomicBoolean();
        var stream = new ByteArrayInputStream(new byte[] {1, 2, 3}) {
            @Override
            public void close() throws IOException {
                if (called.compareAndSet(false, true)) {
                    if (configure) {
                        HttpClients.configure(HttpClientConfig.defaults());
                    } else {
                        HttpClients.shutdown();
                    }
                }
                super.close();
            }
        };
        var body = new MultipartRequestBody(Map.of(), List.of(),
            List.of(new MultipartStreamPart("file", stream, "file.bin", "application/octet-stream")));
        assertEquals(200, CompletableFuture.supplyAsync(() -> HttpClients.post(baseUrl + "/echo", body))
            .get(3, TimeUnit.SECONDS).statusCode());
        assertTrue(called.get());
        assertTrue(clientEvictor.join(Duration.ofSeconds(3)));
        if (configure) {
            assertEquals(200, HttpClients.get(baseUrl + "/echo").statusCode());
        } else {
            HttpClientException rejected = assertThrows(HttpClientException.class,
                () -> HttpClients.get(baseUrl + "/echo"));
            assertEquals(HttpErrorType.CLIENT_CLOSED, rejected.getErrorType());
        }
    }

    /** 交错执行多次切换和关闭，验证老请求完成后各代连接池均可回收。 */
    @Test
    void concurrentLifecycleChangesRetireAllPoolsAfterRequestsDrain() throws Exception {
        Set<Thread> unrelated = idleConnectionEvictors();
        unrelated.remove(clientEvictor);
        HttpRequestData blocking = blockingRequest();
        CompletableFuture<HttpResponseData> request = CompletableFuture.supplyAsync(
            () -> HttpClients.execute(blocking));
        Set<Thread> observed;
        try {
            assertTrue(blockingRequestStarted.await(3, TimeUnit.SECONDS));
            HttpClientConfig config = HttpClientConfig.defaults();
            CompletableFuture<Void> traffic = CompletableFuture.runAsync(this::sendRequestsDuringChanges);
            CompletableFuture<?>[] changes = IntStream.range(0, 24)
                .mapToObj(index -> CompletableFuture.runAsync(() -> {
                    if (index % 3 == 0) {
                        HttpClients.shutdown();
                    } else {
                        HttpClients.configure(config);
                    }
                }))
                .toArray(CompletableFuture<?>[]::new);
            CompletableFuture.allOf(changes).get(5, TimeUnit.SECONDS);
            traffic.get(5, TimeUnit.SECONDS);
            observed = idleConnectionEvictors();
            observed.removeAll(unrelated);
            assertTrue(observed.contains(clientEvictor));
            HttpClients.shutdown();
        } finally {
            releaseBlockingRequest.countDown();
        }
        assertEquals(200, request.get(3, TimeUnit.SECONDS).statusCode());
        for (Thread evictor : observed) {
            assertTrue(evictor.join(Duration.ofSeconds(3)));
        }
    }

    /** 并发切换期间只接受正常响应或已关闭状态，传输失败表明连接池可能提前被关闭。 */
    private void sendRequestsDuringChanges() {
        for (int index = 0; index < 32; index++) {
            try {
                assertEquals(200, HttpClients.get(baseUrl + "/echo").statusCode());
            } catch (HttpClientException exception) {
                assertEquals(HttpErrorType.CLIENT_CLOSED, exception.getErrorType());
            }
        }
    }

    /** 延长慢请求读取超时，让测试可通过闩锁控制完成时机。 */
    private HttpRequestData blockingRequest() {
        return HttpRequestData.get(baseUrl + "/blocking").timeout(Duration.ofSeconds(15)).build();
    }

    private void echo(HttpExchange exchange) throws IOException {
        remotePorts.add(exchange.getRemoteAddress().getPort());
        byte[] requestBody = exchange.getRequestBody().readAllBytes();
        EchoResponse response = new EchoResponse(
            exchange.getRequestMethod(),
            exchange.getRequestURI().getRawQuery(),
            exchange.getRequestHeaders().getFirst("Content-Type"),
            exchange.getRequestHeaders().getFirst("X-Test"),
            new String(requestBody, StandardCharsets.UTF_8),
            requestBody);
        respond(exchange, 200, objectMapper.writeValueAsString(response));
    }

    private void respond(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "text/plain; charset=UTF-8");
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }

    /** 找到本次构建客户端时启动的回收线程，供测试等待该实例释放。 */
    private static Thread configureAndFindEvictor(HttpClientConfig config) {
        Set<Thread> previous = idleConnectionEvictors();
        HttpClients.configure(config);
        return idleConnectionEvictors().stream().filter(thread -> !previous.contains(thread)).findFirst().orElseThrow();
    }

    /** 获取当前存活的 Apache 客户端回收线程。 */
    private static Set<Thread> idleConnectionEvictors() {
        return Thread.getAllStackTraces().keySet().stream()
            .filter(Thread::isAlive)
            .filter(thread -> thread.getName().startsWith("idle-connection-evictor"))
            .collect(Collectors.toSet());
    }

    /**
     * 本地回显服务响应。
     *
     * @param method HTTP 方法
     * @param rawQuery 未解码查询字符串
     * @param contentType 请求媒体类型
     * @param testHeader 测试请求头
     * @param body UTF-8 请求体
     * @param rawBodyBytes 原始请求体字节
     */
    private record EchoResponse(
        String method,
        String rawQuery,
        String contentType,
        String testHeader,
        String body,
        byte[] rawBodyBytes) {
    }

    /**
     * JSON 转换测试对象。
     *
     * @param name 名称
     */
    private record SamplePayload(String name) {
    }

    /**
     * 可观测是否已关闭的输入流测试替身，用于验证 {@link HttpClients} 是否按约定关闭流文件字段的输入流。
     */
    private static final class TrackingInputStream extends ByteArrayInputStream {

        private volatile boolean closed;

        TrackingInputStream(byte[] buffer) {
            super(buffer);
        }

        @Override
        public void close() throws IOException {
            closed = true;
            super.close();
        }

        boolean closed() {
            return closed;
        }
    }
}

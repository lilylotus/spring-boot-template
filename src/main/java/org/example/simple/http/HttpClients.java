package org.example.simple.http;

import java.io.IOException;
import java.io.InputStream;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;

import javax.net.ssl.SSLContext;

import org.apache.hc.client5.http.ConnectTimeoutException;
import org.apache.hc.client5.http.classic.methods.HttpUriRequestBase;
import org.apache.hc.client5.http.config.ConnectionConfig;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.entity.UrlEncodedFormEntity;
import org.apache.hc.client5.http.entity.mime.MultipartEntityBuilder;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClientBuilder;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManager;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
import org.apache.hc.client5.http.ssl.ClientTlsStrategyBuilder;
import org.apache.hc.client5.http.ssl.NoopHostnameVerifier;
import org.apache.hc.core5.http.ConnectionRequestTimeoutException;
import org.apache.hc.core5.http.ContentType;
import org.apache.hc.core5.http.Header;
import org.apache.hc.core5.http.HttpEntity;
import org.apache.hc.core5.http.NameValuePair;
import org.apache.hc.core5.http.io.entity.ByteArrayEntity;
import org.apache.hc.core5.http.io.entity.EntityUtils;
import org.apache.hc.core5.http.io.entity.FileEntity;
import org.apache.hc.core5.http.message.BasicNameValuePair;
import org.apache.hc.core5.net.URIBuilder;
import org.apache.hc.core5.pool.PoolConcurrencyPolicy;
import org.apache.hc.core5.pool.PoolReusePolicy;
import org.apache.hc.core5.ssl.SSLContextBuilder;
import org.apache.hc.core5.util.TimeValue;
import org.apache.hc.core5.util.Timeout;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/**
 * 支持常用请求方法、请求体编码和 JSON 响应转换的静态 HTTP 工具类。
 * <p>
 * 同一客户端配置下的静态请求共享线程安全的连接池。首次请求使用安全默认配置，应用可通过
 * {@link #configure(HttpClientConfig)} 设置全局配置，并在停止时调用 {@link #shutdown()}。
 * 配置切换期间，已登记的请求继续使用原连接池，后续请求使用新连接池。
 * 调用示例：
 * <pre>{@code
 * HttpResponseData response = HttpClients.get("http://127.0.0.1:23456/hello");
 * }</pre>
 */
public final class HttpClients {

    private static final Logger LOGGER = LoggerFactory.getLogger(HttpClients.class);
    /** 仅用于串行构建首次使用的默认客户端。 */
    private static final Object DEFAULT_INITIALIZATION_LOCK = new Object();
    private static final AtomicReference<RuntimeState> RUNTIME = new AtomicReference<>(InactiveRuntime.UNINITIALIZED);

    /** 通过私有构造器限制工具类的使用方式为静态调用。 */
    private HttpClients() {
        throw new UnsupportedOperationException("HTTP 工具类不能实例化");
    }

    /**
     * 原子替换静态全局客户端配置。
     * <p>
     * 新客户端发布后即返回。已登记的请求继续使用旧客户端，旧连接池在这些请求结束后异步关闭。
     * 异步关闭失败记录到日志。启用跳过 SSL 校验会使连接可能遭受中间人攻击，仅应用于受控测试或可信内网环境。
     *
     * @param config 新的静态全局配置
     * @throws NullPointerException 配置为空时抛出
     * @throws HttpClientException 新客户端创建失败时抛出
     */
    public static void configure(HttpClientConfig config) {
        Objects.requireNonNull(config, "HTTP 客户端配置不能为空");
        replaceRuntime(new ClientRuntime(config));
    }

    /**
     * 发送请求并返回完整缓冲的原始响应。
     *
     * @param request 请求描述
     * @return 原始响应
     * @throws HttpClientException 客户端关闭、请求失败、超时或状态非 {@code 2xx} 时抛出
     */
    public static HttpResponseData execute(HttpRequestData request) {
        Objects.requireNonNull(request, "HTTP 请求不能为空");
        return withRuntime(current -> current.execute(request));
    }

    /**
     * 发送请求并将 JSON 响应转换为普通对象。
     *
     * @param request 请求描述
     * @param responseType 响应目标类型
     * @param <T> 响应对象类型
     * @return 转换后的响应对象
     * @throws HttpClientException 请求或 JSON 转换失败时抛出
     */
    public static <T> T executeJson(HttpRequestData request, Class<T> responseType) {
        Objects.requireNonNull(request, "HTTP 请求不能为空");
        Objects.requireNonNull(responseType, "JSON 响应目标类型不能为空");
        return withRuntime(current -> current.executeJson(request, responseType));
    }

    /**
     * 发送请求并将 JSON 响应转换为保留泛型信息的对象。
     *
     * @param request 请求描述
     * @param responseType 响应目标类型引用
     * @param <T> 响应对象类型
     * @return 转换后的响应对象
     * @throws HttpClientException 请求或 JSON 转换失败时抛出
     */
    public static <T> T executeJson(HttpRequestData request, TypeReference<T> responseType) {
        Objects.requireNonNull(request, "HTTP 请求不能为空");
        Objects.requireNonNull(responseType, "JSON 响应目标类型不能为空");
        return withRuntime(current -> current.executeJson(request, responseType));
    }

    /**
     * 静态发送不带请求体的 GET 请求。
     *
     * @param url HTTP 或 HTTPS URL 文本，例如 {@code http://127.0.0.1:23456/hello}
     * @return 原始响应
     */
    public static HttpResponseData get(String url) {
        return execute(HttpRequestData.get(url).build());
    }

    /**
     * 静态发送带请求体的 POST 请求。
     *
     * @param url HTTP 或 HTTPS URL 文本，例如 {@code http://127.0.0.1:23456/hello}
     * @param body 请求体
     * @return 原始响应
     */
    public static HttpResponseData post(String url, HttpRequestBody body) {
        return execute(HttpRequestData.post(url).body(body).build());
    }

    /**
     * 静态发送带请求体的 PUT 请求。
     *
     * @param url HTTP 或 HTTPS URL 文本，例如 {@code http://127.0.0.1:23456/hello}
     * @param body 请求体
     * @return 原始响应
     */
    public static HttpResponseData put(String url, HttpRequestBody body) {
        return execute(HttpRequestData.put(url).body(body).build());
    }

    /**
     * 静态发送不带请求体的 DELETE 请求。
     *
     * @param url HTTP 或 HTTPS URL 文本，例如 {@code http://127.0.0.1:23456/hello}
     * @return 原始响应
     */
    public static HttpResponseData delete(String url) {
        return execute(HttpRequestData.delete(url).build());
    }

    /**
     * 静态发送带请求体的 DELETE 请求。
     *
     * @param url HTTP 或 HTTPS URL 文本，例如 {@code http://127.0.0.1:23456/hello}
     * @param body 请求体
     * @return 原始响应
     */
    public static HttpResponseData delete(String url, HttpRequestBody body) {
        return execute(HttpRequestData.delete(url).body(body).build());
    }

    /**
     * 幂等关闭静态共享连接池。
     * <p>
     * 停止接收新请求后即返回。已登记的请求结束后异步释放连接池，关闭失败记录到日志。
     * 调用 {@link #configure(HttpClientConfig)} 发布新配置后可恢复接收请求。
     */
    public static void shutdown() {
        replaceRuntime(InactiveRuntime.CLOSED);
    }

    /** 发布新的准入状态，并将旧客户端标记为待回收。 */
    private static void replaceRuntime(RuntimeState replacement) {
        if (RUNTIME.getAndSet(replacement) instanceof ClientRuntime previous) {
            previous.retire();
        }
    }

    /**
     * 为请求取得一个有效的客户端实例，执行完成后归还使用权。
     * <p>
     * 登记后确认全局状态仍指向该实例。确认失败时归还使用权并重试，避免请求进入刚被替换的连接池。
     * 确认成功后，请求处理及调用方回调均在生命周期锁外执行。
     *
     * @param action 使用客户端执行的请求操作
     * @param <T> 操作结果类型
     * @return 请求操作的结果
     * @throws HttpClientException 静态客户端已关闭时抛出
     */
    private static <T> T withRuntime(Function<ClientRuntime, T> action) {
        while (true) {
            RuntimeState state = RUNTIME.get();
            if (state == InactiveRuntime.UNINITIALIZED) {
                initializeDefaultRuntimeIfNeeded();
                continue;
            }
            if (state == InactiveRuntime.CLOSED) {
                throw new HttpClientException(HttpErrorType.CLIENT_CLOSED, "HTTP 静态客户端已关闭");
            }
            ClientRuntime current = (ClientRuntime) state;
            if (current.tryAcquire()) {
                try {
                    // 以复核通过的时刻作为请求登记生效的边界，之后的配置切换不影响此请求。
                    if (RUNTIME.get() == current) {
                        return action.apply(current);
                    }
                } finally {
                    current.release();
                }
            }
        }
    }

    /** 仅在首次请求时构建默认实例，显式配置与关闭可以独立发布。 */
    private static void initializeDefaultRuntimeIfNeeded() {
        ClientRuntime candidate;
        synchronized (DEFAULT_INITIALIZATION_LOCK) {
            if (RUNTIME.get() != InactiveRuntime.UNINITIALIZED) {
                return;
            }
            candidate = new ClientRuntime(HttpClientConfig.defaults());
            if (RUNTIME.compareAndSet(InactiveRuntime.UNINITIALIZED, candidate)) {
                return;
            }
        }
        // 显式配置或关闭可能先发布。落选的默认实例在初始化同步区外安排回收。
        candidate.retire();
    }

    /** 构建客户端并转移连接池所有权，失败时释放未交接的连接池。 */
    private static CloseableHttpClient createApacheClient(HttpClientConfig config) {
        HttpConnectionPoolConfig poolConfig = config.connectionPoolConfig();
        PoolingHttpClientConnectionManager connectionManager = createConnectionManager(config);
        try {
            HttpClientBuilder clientBuilder = org.apache.hc.client5.http.impl.classic.HttpClients.custom()
                .setConnectionManager(connectionManager)
                .setDefaultRequestConfig(createRequestConfig(config.connectTimeout(), config.responseTimeout()))
                .evictExpiredConnections()
                .evictIdleConnections(toTimeValue(poolConfig.idleEvictionTimeout(), "空闲连接回收时长"))
                .disableAutomaticRetries();
            return clientBuilder.build();
        } catch (RuntimeException | Error failure) {
            try {
                connectionManager.close();
            } catch (RuntimeException closeFailure) {
                failure.addSuppressed(closeFailure);
            }
            throw failure;
        }
    }

    /**
     * 按客户端配置创建连接池，严格限制总连接数和单路由连接数。
     * 优先复用最近使用的连接，并启用连接池在锁外销毁被淘汰的连接。
     *
     * @param config 客户端配置，包含连接池容量、连接超时及连接校验选项
     * @return 新的连接池管理器，由客户端或调用方接管其生命周期
     */
    static PoolingHttpClientConnectionManager createConnectionManager(HttpClientConfig config) {
        HttpConnectionPoolConfig poolConfig = config.connectionPoolConfig();
        PoolingHttpClientConnectionManagerBuilder managerBuilder =
            PoolingHttpClientConnectionManagerBuilder.create()
                .setMaxConnTotal(poolConfig.maxTotalConnections())
                .setMaxConnPerRoute(poolConfig.maxConnectionsPerRoute())
                .setPoolConcurrencyPolicy(PoolConcurrencyPolicy.STRICT)
                .setConnPoolPolicy(PoolReusePolicy.LIFO)
                .setOffLockDisposalEnabled(true);
        if (config.skipSslVerification()) {
            managerBuilder.setTlsSocketStrategy(createInsecureTlsStrategy());
        }
        managerBuilder.setDefaultConnectionConfig(ConnectionConfig.custom()
            .setConnectTimeout(toTimeout(config.connectTimeout(), "连接超时"))
            .setSocketTimeout(toTimeout(config.responseTimeout(), "响应超时"))
            .setTimeToLive(toTimeValue(poolConfig.connectionTimeToLive(), "连接最长存活时间"))
            .setValidateAfterInactivity(
                toTimeValue(poolConfig.validateAfterInactivity(), "连接空闲校验时长"))
            .build());
        return managerBuilder.build();
    }

    /** 为显式启用跳过校验的配置创建 TLS 策略，跳过证书链和主机名校验。 */
    private static org.apache.hc.client5.http.ssl.TlsSocketStrategy createInsecureTlsStrategy() {
        try {
            SSLContext sslContext = SSLContextBuilder.create()
                .loadTrustMaterial((certificateChain, authenticationType) -> true)
                .build();
            return ClientTlsStrategyBuilder.create()
                .setSslContext(sslContext)
                .setHostnameVerifier(NoopHostnameVerifier.INSTANCE)
                .buildClassic();
        } catch (Exception exception) {
            throw new HttpClientException(HttpErrorType.INVALID_ARGUMENT, "创建跳过 SSL 校验的客户端失败", exception);
        }
    }

    /**
     * 构建请求级超时配置。连接建立超时由连接管理器配置。
     *
     * @param connectTimeout 用于限制从连接池获取连接的等待时间
     * @param responseTimeout 本次请求使用的响应超时
     * @return Apache HttpClient 请求配置
     */
    static RequestConfig createRequestConfig(Duration connectTimeout, Duration responseTimeout) {
        return RequestConfig.custom()
            .setConnectionRequestTimeout(toTimeout(connectTimeout, "连接超时"))
            .setResponseTimeout(toTimeout(responseTimeout, "响应超时"))
            .build();
    }

    /** 校验时长，并以毫秒为单位转换成 Apache HttpClient 的超时值。 */
    private static Timeout toTimeout(Duration duration, String name) {
        return Timeout.ofMilliseconds(HttpTimeouts.requireValid(duration, name).toMillis());
    }

    /** 校验连接管理时长，并转换成 Apache HttpClient 所需的时间值。 */
    private static TimeValue toTimeValue(Duration duration, String name) {
        return TimeValue.ofMilliseconds(HttpTimeouts.requireValid(duration, name).toMillis());
    }

    /** 在 URL 原有查询参数后追加 UTF-8 编码参数，同名参数按多值传递。 */
    private static URI appendQueryParameters(String url, Map<String, List<String>> parameters) {
        try {
            URIBuilder builder = new URIBuilder(url, StandardCharsets.UTF_8);
            parameters.forEach((name, values) -> values.forEach(value -> builder.addParameter(name, value)));
            return builder.build();
        } catch (Exception exception) {
            throw new HttpClientException(HttpErrorType.INVALID_ARGUMENT, "构建请求 URL 失败", exception);
        }
    }

    /** 将表单字段展开为键值对，同一字段的多个值分别保留。 */
    private static List<NameValuePair> toNameValuePairs(Map<String, List<String>> values) {
        List<NameValuePair> pairs = new ArrayList<>();
        values.forEach((name, fieldValues) ->
            fieldValues.forEach(value -> pairs.add(new BasicNameValuePair(name, value))));
        return pairs;
    }

    /** 按响应头原有名称收集头字段，同名字段的值按收到的顺序追加。 */
    private static Map<String, List<String>> collectHeaders(Header[] headers) {
        Map<String, List<String>> values = new LinkedHashMap<>();
        for (Header header : headers) {
            values.computeIfAbsent(header.getName(), ignored -> new ArrayList<>()).add(header.getValue());
        }
        return values;
    }

    /** 在构造文件实体时检查文件仍存在且可读，提前报告无效的上传路径。 */
    private static void requireReadable(Path path) {
        if (!Files.isRegularFile(path) || !Files.isReadable(path)) {
            throw new HttpClientException(
                HttpErrorType.INVALID_ARGUMENT,
                "请求文件在执行时不存在或不可读: " + path);
        }
    }

    /** 收集需要在请求结束时关闭的 multipart 上传流。 */
    private static List<InputStream> collectStreamPartInputStreams(HttpRequestData request) {
        return request.body()
            .filter(MultipartRequestBody.class::isInstance)
            .map(MultipartRequestBody.class::cast)
            .map(body -> body.streamParts().stream().map(MultipartStreamPart::inputStream).toList())
            .orElseGet(List::of);
    }

    /** 逐个关闭上传流，单个流抛出 I/O 异常时继续关闭剩余流。 */
    private static void closeQuietly(List<InputStream> streams) {
        for (InputStream stream : streams) {
            try {
                stream.close();
            } catch (IOException ignored) {
                // 关闭调用方提供的流失败时不覆盖原始请求结果或异常。
            }
        }
    }

    /** 将底层 I/O 异常归类为超时或传输失败，并保留原始异常链。 */
    private static HttpClientException transportFailure(IOException exception) {
        if (isTimeout(exception)) {
            return new HttpClientException(HttpErrorType.TIMEOUT, "HTTP 请求超时", exception);
        }
        return new HttpClientException(HttpErrorType.TRANSPORT, "HTTP 请求传输失败", exception);
    }

    /** 沿异常因果链查找套接字、连接建立或连接池获取阶段的超时。 */
    private static boolean isTimeout(Throwable throwable) {
        Throwable current = throwable;
        while (current != null) {
            if (current instanceof SocketTimeoutException
                || current instanceof ConnectTimeoutException
                || current instanceof ConnectionRequestTimeoutException) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    /** 全局请求准入状态。 */
    private sealed interface RuntimeState permits InactiveRuntime, ClientRuntime {
    }

    /** 当前没有可用客户端时的两种状态，关闭后须显式配置才能恢复。 */
    private enum InactiveRuntime implements RuntimeState {
        UNINITIALIZED,
        CLOSED
    }

    /** 与一份不可变全局配置绑定的客户端，退役后继续服务已登记的请求。 */
    private static final class ClientRuntime implements RuntimeState {

        private static final long RETIRED = Long.MIN_VALUE;

        private final HttpClientConfig config;
        private final ObjectMapper objectMapper;
        private final CloseableHttpClient httpClient;
        /** 符号位标记退役，其余位记录在途使用数。 */
        private final AtomicLong usage = new AtomicLong();
        /** 避免持有过期引用的探测线程反复触发清理。 */
        private final AtomicBoolean closeScheduled = new AtomicBoolean();

        /** 从同一配置创建共享客户端和 JSON 映射上下文。 */
        private ClientRuntime(HttpClientConfig config) {
            this.config = config;
            objectMapper = config.objectMapper();
            httpClient = createApacheClient(config);
        }

        /** 尝试登记请求，退役实例拒绝授予使用权。 */
        private boolean tryAcquire() {
            if (usage.getAndIncrement() >= 0) {
                return true;
            }
            // 退役后才到达的登记只回退计数，不会触碰已关闭的连接池。
            release();
            return false;
        }

        /** 归还请求使用权，由最后一个请求负责提交已退役实例的清理。 */
        private void release() {
            if (usage.decrementAndGet() == RETIRED) {
                closeAsync();
            }
        }

        /** 停止登记，空闲时立即提交清理，在途请求负责归还其余使用权。 */
        private void retire() {
            if (usage.getAndUpdate(current -> current | RETIRED) == 0) {
                closeAsync();
            }
        }

        /** 确保每个退役实例只提交一次后台关闭任务，释放连接池和空闲连接回收线程。 */
        private void closeAsync() {
            if (!closeScheduled.compareAndSet(false, true)) {
                return;
            }
            Thread.ofVirtual().name("http-client-close").inheritInheritableThreadLocals(false).start(() -> {
                try {
                    httpClient.close();
                } catch (IOException | RuntimeException exception) {
                    LOGGER.warn("关闭已退役的 HTTP 客户端失败", exception);
                }
            });
        }

        /**
         * 在当前客户端上执行请求并完整读取响应。进入传输阶段后，无论结果如何都负责关闭上传流。
         *
         * @param request 请求方法、地址、头字段和请求体的描述
         * @return 成功响应的状态码、响应头与完整响应体
         * @throws HttpClientException 请求构建、传输或 HTTP 状态检查失败时抛出
         */
        private HttpResponseData execute(HttpRequestData request) {
            HttpUriRequestBase apacheRequest = createApacheRequest(request);
            List<InputStream> streamsToClose = collectStreamPartInputStreams(request);
            try {
                return httpClient.execute(apacheRequest, response -> {
                    byte[] body = response.getEntity() == null
                        ? new byte[0]
                        : EntityUtils.toByteArray(response.getEntity());
                    HttpResponseData responseData = new HttpResponseData(
                        response.getCode(),
                        collectHeaders(response.getHeaders()),
                        body);
                    // 状态异常携带已缓冲的响应，便于调用方读取服务端返回的错误详情。
                    if (response.getCode() < 200 || response.getCode() >= 300) {
                        throw new HttpClientException(
                            HttpErrorType.HTTP_STATUS,
                            "HTTP 服务返回非成功状态: " + response.getCode(),
                            responseData);
                    }
                    return responseData;
                });
            } catch (HttpClientException exception) {
                throw exception;
            } catch (IOException exception) {
                throw transportFailure(exception);
            } finally {
                closeQuietly(streamsToClose);
            }
        }

        /** 请求成功后，使用当前客户端配置的映射器反序列化普通目标类型。 */
        private <T> T executeJson(HttpRequestData request, Class<T> responseType) {
            HttpResponseData response = execute(request);
            try {
                return objectMapper.readValue(response.body(), responseType);
            } catch (RuntimeException exception) {
                throw new HttpClientException(HttpErrorType.JSON_CONVERSION, "JSON 响应转换失败", exception);
            }
        }

        /** 请求成功后，按类型引用中的完整泛型信息反序列化响应。 */
        private <T> T executeJson(HttpRequestData request, TypeReference<T> responseType) {
            HttpResponseData response = execute(request);
            try {
                return objectMapper.readValue(response.body(), responseType);
            } catch (RuntimeException exception) {
                throw new HttpClientException(HttpErrorType.JSON_CONVERSION, "JSON 响应转换失败", exception);
            }
        }

        /**
         * 将请求描述转换为 Apache 请求，写入 URL、请求头和请求实体。
         * 单次请求配置只覆盖响应超时，连接池获取时间仍使用客户端配置。
         */
        private HttpUriRequestBase createApacheRequest(HttpRequestData request) {
            URI requestUri = appendQueryParameters(request.url(), request.queryParameters());
            HttpUriRequestBase apacheRequest = new HttpUriRequestBase(request.method().name(), requestUri);
            request.headers().forEach((name, values) ->
                values.forEach(value -> apacheRequest.addHeader(name, value)));
            request.body().ifPresent(body -> apacheRequest.setEntity(createEntity(body)));
            Duration responseTimeout = request.timeout().orElse(config.responseTimeout());
            apacheRequest.setConfig(createRequestConfig(config.connectTimeout(), responseTimeout));
            return apacheRequest;
        }

        /**
         * 按请求体类型选择 JSON、表单、multipart 或文件实体。
         * JSON 与 URL 编码表单使用 UTF-8，文件实体沿用调用方指定的媒体类型。
         */
        private HttpEntity createEntity(HttpRequestBody body) {
            if (body instanceof JsonRequestBody(Object value)) {
                try {
                    return new ByteArrayEntity(
                        objectMapper.writeValueAsBytes(value),
                        ContentType.APPLICATION_JSON.withCharset(StandardCharsets.UTF_8));
                } catch (RuntimeException exception) {
                    throw new HttpClientException(HttpErrorType.JSON_CONVERSION, "JSON 请求序列化失败", exception);
                }
            }
            if (body instanceof FormRequestBody(Map<String, List<String>> fields)) {
                return new UrlEncodedFormEntity(toNameValuePairs(fields), StandardCharsets.UTF_8);
            }
            if (body instanceof MultipartRequestBody multipartBody) {
                return createMultipartEntity(multipartBody);
            }
            if (body instanceof BinaryRequestBody(Path path, String contentType)) {
                requireReadable(path);
                return new FileEntity(path.toFile(), ContentType.parse(contentType));
            }
            throw new HttpClientException(HttpErrorType.INVALID_ARGUMENT, "不支持的 HTTP 请求体类型");
        }

        /**
         * 将文本字段、本地文件和输入流组装为 multipart 实体，各文件字段保留文件名和媒体类型。
         * 输入流交给实体在发送阶段读取，随后由请求执行方法统一关闭。
         */
        private HttpEntity createMultipartEntity(MultipartRequestBody body) {
            MultipartEntityBuilder builder = MultipartEntityBuilder.create().setCharset(StandardCharsets.UTF_8);
            ContentType textContentType = ContentType.TEXT_PLAIN.withCharset(StandardCharsets.UTF_8);
            body.textFields().forEach((name, values) ->
                values.forEach(value -> builder.addTextBody(name, value, textContentType)));
            body.fileParts().forEach(part -> {
                requireReadable(part.path());
                builder.addBinaryBody(
                    part.fieldName(),
                    part.path(),
                    ContentType.parse(part.contentType()),
                    part.fileName());
            });
            body.streamParts().forEach(part -> builder.addBinaryBody(
                part.fieldName(),
                part.inputStream(),
                ContentType.parse(part.contentType()),
                part.fileName()));
            return builder.build();
        }

    }
}

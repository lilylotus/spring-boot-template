package org.example.simple.nio;

import org.example.simple.nio.classic.EchoClient;
import org.example.simple.nio.reactor.NioEchoClient;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.EOFException;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 在回环地址上验证四种服务模型的互通性、线程归属和资源释放。
 */
@Timeout(20)
class EchoServerTest {
    private static final InetSocketAddress LOCAL = new InetSocketAddress("127.0.0.1", 0);
    private static final String BASE = "org.example.simple.nio.";
    private static final String[] MODELS = {"classic", "reactor.basic", "reactor.thread", "reactor.multiple"};

    // 不占用固定端口，直接验证四组入口共用的默认值和命令行覆盖规则。
    @Test
    void usesModelPortUnlessExplicitlyOverridden() {
        int[] ports = {
                org.example.simple.nio.classic.EchoServer.DEFAULT_PORT,
                org.example.simple.nio.reactor.basic.EchoServer.DEFAULT_PORT,
                org.example.simple.nio.reactor.thread.EchoServer.DEFAULT_PORT,
                org.example.simple.nio.reactor.multiple.EchoServer.DEFAULT_PORT
        };
        assertArrayEquals(new int[]{9001, 9002, 9003, 9004}, ports);
        for (int port : ports) {
            assertEquals(new InetSocketAddress("127.0.0.1", port), EchoService.address(new String[0], port));
            assertEquals(port, EchoService.address(new String[]{"127.0.0.1"}, port).getPort());
            assertEquals(9999, EchoService.address(new String[]{"127.0.0.1", "9999"}, port).getPort());
            assertEquals(0, EchoService.address(new String[]{"127.0.0.1", "0"}, port).getPort());
        }
    }

    // 为参数化测试提供四种服务模型。
    static Stream<String> models() {
        return Stream.of(MODELS);
    }

    // 在本机临时端口启动指定模型，避免测试之间争用端口。
    private static EchoService start(String model) throws IOException {
        return switch (model) {
            case "classic" -> new org.example.simple.nio.classic.EchoServer(LOCAL);
            case "reactor.basic" -> new org.example.simple.nio.reactor.basic.EchoServer(LOCAL);
            case "reactor.thread" -> new org.example.simple.nio.reactor.thread.EchoServer(LOCAL);
            case "reactor.multiple" -> new org.example.simple.nio.reactor.multiple.EchoServer(LOCAL);
            default -> throw new IllegalArgumentException(model);
        };
    }

    // 建立有连接和读取超时限制的测试连接。
    private static Socket connect(EchoService server) throws IOException {
        Socket socket = new Socket();
        socket.connect(new InetSocketAddress(LOCAL.getAddress(), server.port()), 3000);
        socket.setSoTimeout(5000);
        return socket;
    }

    // 验证每个客户端入口都能访问指定服务端，并检查跨块的多字节文本。
    @ParameterizedTest
    @MethodSource("models")
    void acceptsAllFourClientEntrypoints(String model) throws Exception {
        try (EchoService server = start(model)) {
            for (String client : MODELS) {
                // 直接运行每个公开入口，校验失败时 main 会抛出异常。
                String[] args = {"127.0.0.1", Integer.toString(server.port()), "回显测试🌊"};
                Class.forName(BASE + client + ".EchoClient").getMethod("main", String[].class)
                        .invoke(null, (Object) args);
            }
            var target = new InetSocketAddress(LOCAL.getAddress(), server.port());
            String large = "跨块🌊".repeat(5000);
            assertEquals(large, EchoClient.echo(target, large, 3000));
            assertEquals(large, NioEchoClient.echo(target, large, 3000));
        }
    }

    // 验证慢连接不会阻塞其他连接，半关闭后仍能按序收齐数据。
    @ParameterizedTest
    @MethodSource("models")
    void preservesBinaryStreamAcrossPartialWritesAndHalfClose(String model) throws Exception {
        try (EchoService server = start(model); Socket slow = connect(server); Socket fast = connect(server)) {
            // 限制接收窗口并推迟读取，使服务端写入受阻。另一条连接必须仍能正常往返。
            slow.setReceiveBufferSize(16384);
            byte[] data = new byte[4 * 1024 * 1024 + 17];
            new Random(42).nextBytes(data);
            var writer = new FutureTask<Void>(() -> {
                var output = slow.getOutputStream();
                for (int offset = 0; offset < data.length; offset += 997) {
                    output.write(data, offset, Math.min(997, data.length - offset));
                }
                slow.shutdownOutput();
                return null;
            });
            Thread.ofPlatform().daemon().start(writer);
            assertEquals(data[0] & 255, slow.getInputStream().read());
            for (int i = 0; i < 10; i++) {
                fast.getOutputStream().write(i);
                assertEquals(i, fast.getInputStream().read());
            }
            byte[] actual = new byte[data.length];
            actual[0] = data[0];
            var input = slow.getInputStream();
            assertEquals(actual.length - 1, input.readNBytes(actual, 1, actual.length - 1));
            assertEquals(-1, input.read());
            writer.get(3, TimeUnit.SECONDS);
            assertArrayEquals(data, actual);
        }
    }

    // 检查各模型的线程数量、异常断开隔离和重复关闭行为。
    @ParameterizedTest
    @MethodSource("models")
    void isolatesResetAndStopsWithIdleClients(String model) throws Exception {
        try (EchoService server = start(model); Socket first = connect(server); Socket second = connect(server)) {
            for (Socket socket : new Socket[]{first, second}) {
                socket.getOutputStream().write(10);
                assertEquals(10, socket.getInputStream().read());
            }
            String prefix = model.equals("classic") ? "classic-handler-" + server.port() + "-" : model + ".EchoServer-";
            Set<Thread> active = threads(prefix);
            assertEquals(switch (model) {
                case "classic" -> 2;
                case "reactor.multiple" -> 3;
                default -> 1;
            }, active.size());
            try (Socket reset = connect(server)) {
                reset.setSoLinger(true, 0);
                reset.getOutputStream().write(33);
                assertEquals(33, reset.getInputStream().read());
            }
            first.getOutputStream().write(42);
            assertEquals(42, first.getInputStream().read());
            int port = server.port();
            server.close();
            server.close();
            assertTrue(active.stream().noneMatch(Thread::isAlive));
            assertEquals(-1, first.getInputStream().read());
            assertEquals(-1, second.getInputStream().read());
            try (ServerSocket rebound = new ServerSocket(port, 1, LOCAL.getAddress())) {
                assertEquals(port, rebound.getLocalPort());
            }
        }
    }

    // 按线程名前缀筛选当前存活的服务线程。
    private static Set<Thread> threads(String prefix) {
        return Thread.getAllStackTraces().keySet().stream()
                .filter(thread -> thread.getName().startsWith(prefix)).collect(Collectors.toSet());
    }

    // 验证池编号按实例区分，同一服务的子 Reactor 共享工作池。
    @Test
    void ownsOneIdentifiablePoolPerServer() throws Exception {
        String single = BASE + "reactor.thread.EchoServer-pool-";
        String multiple = BASE + "reactor.multiple.EchoServer-pool-";
        try (var a = start("reactor.thread"); var b = start("reactor.thread"); var c = start("reactor.multiple")) {
            for (var server : new EchoService[]{a, b, c, c, c, c}) {
                var target = new InetSocketAddress(LOCAL.getAddress(), server.port());
                assertEquals("并发", EchoClient.echo(target, "并发", 2000));
            }
            Set<Thread> workers = threads(single);
            assertEquals(2, workers.size());
            assertTrue(workers.stream().allMatch(t -> t.getName().endsWith("-worker-1")));
            assertEquals(2, workers.stream().map(Thread::getName).distinct().count());
            assertEquals(2, threads(multiple).size());
            assertEquals(1, threads(multiple).stream().map(t -> t.getName().split("-worker-")[0]).distinct().count());
            a.close();
            assertEquals(1, threads(single).size());
            for (var server : new EchoService[]{b, c}) {
                assertEquals("继续", EchoClient.echo(new InetSocketAddress("127.0.0.1", server.port()), "继续", 2000));
            }
        }
        assertTrue(threads(single).isEmpty());
        assertTrue(threads(multiple).isEmpty());
    }

    // 分别模拟错误回显、提前关闭和无响应，核对两种客户端的异常。
    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void detectsWrongReplyEarlyEofAndTimeout(boolean nio) throws Exception {
        for (int mode = 0; mode < 3; mode++) {
            try (ServerSocket listener = new ServerSocket(0, 1, LOCAL.getAddress())) {
                var address = new InetSocketAddress(LOCAL.getAddress(), listener.getLocalPort());
                int timeout = mode == 2 ? 500 : 3000;
                var client = new FutureTask<>(() -> assertThrows(IOException.class, () -> {
                    if (nio) {
                        NioEchoClient.echo(address, "A", timeout);
                    } else {
                        EchoClient.echo(address, "A", timeout);
                    }
                }));
                Thread.ofPlatform().daemon().start(client);
                listener.setSoTimeout(3000);
                try (Socket socket = listener.accept()) {
                    assertEquals(65, socket.getInputStream().read());
                    if (mode == 0) {
                        socket.getOutputStream().write(66);
                        assertEquals("回显内容不一致", client.get().getMessage());
                    } else if (mode == 1) {
                        socket.shutdownOutput();
                        assertInstanceOf(EOFException.class, client.get());
                    } else {
                        assertInstanceOf(SocketTimeoutException.class, client.get());
                    }
                }
            }
        }
    }
}

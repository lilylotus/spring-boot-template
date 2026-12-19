package org.example.simple.nio.reactor;

import org.example.simple.nio.EchoService;

import java.io.EOFException;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.SocketTimeoutException;
import java.nio.ByteBuffer;
import java.nio.channels.SelectionKey;
import java.nio.channels.Selector;
import java.nio.channels.SocketChannel;
import java.util.Arrays;
import java.util.concurrent.TimeUnit;

import static java.nio.charset.StandardCharsets.UTF_8;

/**
 * 三种 Reactor 示例共用的单连接客户端。调用线程驱动连接、发送和接收三个阶段。
 */
public final class NioEchoClient {
    private NioEchoClient() {
    }

    /**
     * 分块发送 UTF-8 文本，并逐字节校验回显内容。
     *
     * @param address 目标服务端地址
     * @param message 待发送的文本
     * @param timeout 建连及每块数据往返的超时时间，单位为毫秒
     * @return 收齐并验证后解码的文本
     * @throws IllegalArgumentException 超时时间不为正数
     * @throws IOException 通信失败、超时、连接提前关闭或内容不一致
     */
    public static String echo(InetSocketAddress address, String message, int timeout) throws IOException {
        if (timeout <= 0) {
            throw new IllegalArgumentException("超时必须为正数");
        }
        byte[] sent = message.getBytes(UTF_8);
        byte[] reply = new byte[sent.length];
        long duration = TimeUnit.MILLISECONDS.toNanos(timeout);
        try (Selector selector = Selector.open(); SocketChannel channel = SocketChannel.open()) {
            channel.configureBlocking(false);
            SelectionKey key = channel.register(selector, 0);
            long deadline = System.nanoTime() + duration;
            // 本地连接有可能立即成功。异步连接必须等 finishConnect 确认后才能读写。
            if (!channel.connect(address)) {
                do {
                    await(key, SelectionKey.OP_CONNECT, deadline);
                } while (!channel.finishConnect());
            }
            for (int offset = 0; offset < sent.length;) {
                int size = Math.min(8192, sent.length - offset);
                ByteBuffer source = ByteBuffer.wrap(sent, offset, size);
                ByteBuffer target = ByteBuffer.wrap(reply, offset, size);
                // 发送和接收共用这一块的期限，短写或分段读取不会重置计时。
                deadline = System.nanoTime() + duration;
                while (source.hasRemaining()) {
                    await(key, SelectionKey.OP_WRITE, deadline);
                    channel.write(source);
                }
                while (target.hasRemaining()) {
                    await(key, SelectionKey.OP_READ, deadline);
                    if (channel.read(target) < 0) {
                        throw new EOFException("尚未收齐回显，连接已关闭");
                    }
                }
                offset += size;
            }
        }
        // UTF-8 字符可能跨块，完整校验字节之后再一次性解码。
        if (!Arrays.equals(sent, reply)) {
            throw new IOException("回显内容不一致");
        }
        return new String(reply, UTF_8);
    }

    // 等待指定事件就绪。多次唤醒共用同一个截止时间，避免延长等待期限。
    private static void await(SelectionKey key, int operation, long deadline) throws IOException {
        Selector selector = key.selector();
        key.interestOps(operation);
        while (true) {
            long remaining = deadline - System.nanoTime();
            if (remaining <= 0 || Thread.currentThread().isInterrupted()) {
                throw new SocketTimeoutException("等待网络事件超时或被中断");
            }
            // select(0) 会无限等待，因此不足一毫秒时仍要传入 1。
            if (selector.select(Math.max(1, TimeUnit.NANOSECONDS.toMillis(remaining))) > 0) {
                selector.selectedKeys().clear();
                return;
            }
        }
    }

    /**
     * 执行一次非阻塞回显并输出校验后的文本。
     *
     * @param args 依次为目标主机、端口和消息文本，均可省略
     * @param defaultPort 同包服务端的默认端口
     * @throws IOException 连接失败、超时或回显校验失败
     */
    public static void run(String[] args, int defaultPort) throws IOException {
        String message = args.length > 2 ? args[2] : "你好，Echo";
        System.out.println(echo(EchoService.address(args, defaultPort), message, 5000));
    }
}

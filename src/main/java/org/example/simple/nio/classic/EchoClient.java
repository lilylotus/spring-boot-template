package org.example.simple.nio.classic;

import org.example.simple.nio.EchoService;

import java.io.EOFException;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.Arrays;

import static java.nio.charset.StandardCharsets.UTF_8;

/**
 * 阻塞客户端。发送一块就收回一块，避免大报文使双方同时卡在写操作上。
 */
public final class EchoClient {
    private EchoClient() {
    }

    /**
     * 分块发送 UTF-8 文本，并逐字节校验回显内容。
     *
     * @param address 目标服务端地址
     * @param message 待发送的文本
     * @param timeout 建连及每次阻塞读取的超时时间，单位为毫秒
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
        try (Socket socket = new Socket()) {
            socket.connect(address, timeout);
            socket.setSoTimeout(timeout);
            var input = socket.getInputStream();
            var output = socket.getOutputStream();
            for (int offset = 0; offset < sent.length;) {
                int size = Math.min(8192, sent.length - offset);
                output.write(sent, offset, size);
                // readNBytes 会继续读取短包，只有流提前结束时才会少于期望长度。
                if (input.readNBytes(reply, offset, size) != size) {
                    throw new EOFException("尚未收齐回显，连接已关闭");
                }
                offset += size;
            }
        }
        if (!Arrays.equals(sent, reply)) {
            throw new IOException("回显内容不一致");
        }
        return new String(reply, UTF_8);
    }

    /**
     * 发送一次消息并输出校验后的回显文本。
     *
     * @param args 依次为目标主机、端口和消息文本，均可省略
     * @throws IOException 连接失败、超时或回显校验失败
     */
    public static void main(String[] args) throws IOException {
        String message = args.length > 2 ? args[2] : "你好，Echo";
        System.out.println(echo(EchoService.address(args, EchoServer.DEFAULT_PORT), message, 5000));
    }
}

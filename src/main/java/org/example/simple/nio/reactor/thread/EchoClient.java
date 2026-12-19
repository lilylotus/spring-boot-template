package org.example.simple.nio.reactor.thread;

import org.example.simple.nio.reactor.NioEchoClient;

import java.io.IOException;

/**
 * 单 Reactor 加工作池示例的客户端。单连接只需一个选择器，服务端的线程分工对客户端透明。
 */
public final class EchoClient {
    private EchoClient() {
    }

    /**
     * 发送一次消息并输出校验后的回显文本。
     *
     * @param args 依次为目标主机、端口和消息文本，均可省略
     * @throws IOException 连接失败、超时或回显校验失败
     */
    public static void main(String[] args) throws IOException {
        NioEchoClient.run(args, EchoServer.DEFAULT_PORT);
    }
}

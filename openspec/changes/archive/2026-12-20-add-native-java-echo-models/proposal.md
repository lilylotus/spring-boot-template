# 原生 Java TCP 回显示例

## Why

用同一回显协议对照《Scalable IO in Java》的四种服务模型，让读者从可运行的代码观察连接分配、事件分发和业务处理的线程边界。

## What Changes

- 在指定的四个包分别提供可独立启动的 EchoServer 和 EchoClient。
- 使用 Java 21 标准库实现阻塞服务、单线程 Reactor、单 Reactor 加工作池、主从 Reactor 加工作池。
- 两种多线程 Reactor 服务端通过 ReactorExecutors 统一创建、各自管理自定义有界线程池，通过中文注释和线程名标明创建者。
- 提供详细中文注释、启动示例及 JUnit 5 互通与并发测试。

## Capabilities

### New Capabilities

- `native-java-echo` 覆盖四种线程模型、TCP 字节流回显、客户端校验及资源释放。

### Modified Capabilities

无。

## Impact

新增代码和测试位于 `org.example.simple.nio` 下，使用说明放在 `docs/`。保留现有 Netty 压测工具和 C++ epoll 服务端的行为及配置，无需新增依赖。

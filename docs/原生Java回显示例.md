# 原生 Java TCP 回显示例

使用 JDK 21，在项目根目录运行 `.\gradlew.bat classes`。确认终端的 `java -version` 也是 21。
以下命令适用于 PowerShell。先在一个窗口启动服务端，再到另一个窗口运行客户端。按 Ctrl+C 停止服务端。

| 线程模型 | 服务端与客户端默认端口 |
| --- | --- |
| BIO，每个连接独立线程 | 9001 |
| 单线程 Reactor | 9002 |
| 单 Reactor + 工作线程池 | 9003 |
| 主 Reactor + 两个子 Reactor + 工作线程池 | 9004 |

## 经典阻塞模型

```powershell
java -cp build/classes/java/main org.example.simple.nio.classic.EchoServer
java -cp build/classes/java/main org.example.simple.nio.classic.EchoClient
```

按《Scalable IO in Java》第 4～5 页阅读 `classic.EchoServer.accept` 和 `handle`。
每次接入都启动一个平台线程，在同一线程循环读写。空闲连接也会占用线程。

## 单线程 Reactor

```powershell
java -cp build/classes/java/main org.example.simple.nio.reactor.basic.EchoServer
java -cp build/classes/java/main org.example.simple.nio.reactor.basic.EchoClient
```

对应第 11～18 页。沿 `EchoServer → Reactor.listen → Reactor.run → Handler.handle` 阅读。
选择器把就绪事件分发给键上附加的接入逻辑或连接处理器。短写后保留当前位置，待可写时继续。

## 单 Reactor 加工作池

```powershell
java -cp build/classes/java/main org.example.simple.nio.reactor.thread.EchoServer
java -cp build/classes/java/main org.example.simple.nio.reactor.thread.EchoClient
```

对应第 19～24 页。观察 `Handler.read` 如何暂停读事件，以及工作线程如何通过 `Reactor.submit` 将结果交还给事件线程。
在 `Handler.complete` 处可看到原事件线程恢复写兴趣。回显计算很轻，线程切换可能增加耗时。

## 主从 Reactor

```powershell
java -cp build/classes/java/main org.example.simple.nio.reactor.multiple.EchoServer
java -cp build/classes/java/main org.example.simple.nio.reactor.multiple.EchoClient
```

对应第 25～26 页。在 `EchoServer.distribute` 处观察新连接轮流分给两个子 Reactor。
每个子 Reactor 独占一个选择器，两个子 Reactor 共享本服务端实例的工作池。

## 参数和线程归属

- 服务端接受 `[host] [port]`，默认主机为 `127.0.0.1`。省略端口时按上表选择，指定端口 0 时由系统自动分配，以控制台输出为准。
- 客户端接受 `[host] [port] [message]`，默认发送“你好，Echo”。上述四条客户端命令均应输出“你好，Echo”。
- 四个客户端可交叉访问任意服务端。客户端按块收齐并校验原始字节，再一次性解码。服务端支持同一连接反复收发，无需换行符。
- 两个多线程版本都调用 `ReactorExecutors.createWorkerPool(EchoServer.class)`。线程数、队列容量和拒绝策略在 `ReactorExecutors` 中统一配置。每个服务端实例独立持有并关闭自己的池。每池两个工作线程，队列容量 256，饱和时拒绝任务并关闭相应连接。
- 运行客户端后，用 `jcmd -l` 查找服务进程，再运行 `jcmd <进程号> Thread.print`。例如 `org.example.simple.nio.reactor.thread.EchoServer-pool-1-worker-2` 表示创建者为单 Reactor 服务端，进程内第一个池的第二个工作线程。

## 验证

在项目根目录运行 `.\gradlew.bat test --tests "org.example.simple.nio.*"`。测试使用本机临时端口，不需要预先启动服务。

# 四种 TCP 回显模型设计

## Context

仓库内的 Netty 客户端用于压测，测试用的 LocalEchoTestServer 也依赖 Netty。本次示例仅使用 JDK 21。页码取自仓库根目录《Scalable IO in Java.pdf》。

## Goals / Non-Goals

保留每种服务模型清晰可追踪的调用路径，共享协议和客户端基础逻辑。示例不实现压测统计、TLS 或自定义帧协议。

## Decisions

### 服务端线程分工

四个包以 `org.example.simple.nio` 为前缀，分别提供 `EchoServer` 和 `EchoClient` 的 main 方法。

| 包后缀 | 参考页 | 接入与读写 | 回显处理 |
| --- | --- | --- | --- |
| classic | 4–5 | ServerSocket 阻塞接入，每个 Socket 新建一个平台线程循环读写 | 在该连接线程执行，便于观察连接数与线程数的关系 |
| reactor.basic | 11–18 | 单线程使用 Selector，按 SelectionKey 附件分发给 Acceptor 或 Handler | 同步处理，展示最小事件循环 |
| reactor.thread | 19–24 | 一个 Reactor 接入并完成所有通道读写 | 工作池生成回显结果，交还原 Reactor |
| reactor.multiple | 25–26 | 主 Reactor 仅接入，轮询交给至少两个各自持有 Selector 的子 Reactor | 共享工作池将结果交还所属子 Reactor |

每个 Reactor 连接依次经历读取、处理、写回。读取为零时等待下次就绪，读到 EOF 时关闭。读到数据后暂停读兴趣，每连接最多处理一块数据。写回前切换缓冲区到读模式，未写完保留位置并监听 OP_WRITE，全部写完清空缓冲区并恢复 OP_READ。这样限制慢连接占用的内存，代价是同一连接无法并行处理多块数据。

工作线程从独立的输入快照构造原样响应，避免跨线程修改通道或缓冲区。注册请求与完成事件先进入所属 Reactor 的线程安全队列，再调用 wakeup()。事件循环处理队列时检查通道和键是否仍有效。回显计算很轻，工作池用于展示任务交接，可能增加延迟。

### 自定义工作线程池与创建者

仅 `org.example.simple.nio.reactor.thread.EchoServer` 和 `org.example.simple.nio.reactor.multiple.EchoServer` 使用工作池。两个类在实例启动时调用 `ReactorExecutors.createWorkerPool(EchoServer.class)`，由该工具类统一配置并显式构造 `ThreadPoolExecutor`，禁止使用 `Executors.newFixedThreadPool` 等快捷工厂。每个服务端实例持有一个独立的池，禁止静态共享。前者供单个 Reactor 使用，后者供同一实例的所有子 Reactor 共享。

构造时显式指定核心与最大线程数、空闲时间及单位、有界 `ArrayBlockingQueue`、自定义 `ThreadFactory` 和 `AbortPolicy`。在创建处用中文注释说明参数取值依据、创建者、使用者及关闭责任。提交方捕获 `RejectedExecutionException` 并关闭被拒绝任务所属连接，避免 I/O 线程代跑或等待。

自定义线程工厂以创建者类名、进程内唯一的池编号和池内线程序号命名工作线程，例如 `reactor.thread.EchoServer-pool-1-worker-1` 和 `reactor.multiple.EchoServer-pool-2-worker-1`。创建池的 EchoServer 在启动失败或关闭时负责终止并等待自己的池退出。子 Reactor 和 Handler 仅提交任务，无权关闭池。

### 客户端与运行方式

服务端参数为 `[host] [port]`，默认地址为 `127.0.0.1`，允许端口 0 并公开实际端口。各包的 EchoServer 定义 DEFAULT_PORT，同包客户端复用该常量。classic、reactor.basic、reactor.thread、reactor.multiple 依次使用 9001、9002、9003、9004，显式指定端口时优先采用传入值。客户端参数为 `[host] [port] [message]`，默认发送“你好，Echo”。一次启动完成一次文本往返，服务端支持长连接多次交互。

经典客户端使用 Socket，三个 Reactor 客户端共用非阻塞 SocketChannel 与 Selector 的连接、写入和读取逻辑。单连接客户端无需分配多个接入线程。按固定上限分块发送，每块收齐等长字节再继续，避免双方同时阻塞于大数据写入。完整校验后统一解码，防止中文跨块乱码。设置连接和回显等待期限。

### 关闭与注释

服务端实现 AutoCloseable。先停止接入，关闭阻塞套接字或唤醒事件循环，回收已注册和待注册的通道、选择器及工作池，等待所属线程退出。启动失败时清理已申请的资源。

类和接口用中文 Javadoc 说明职责、对应图示和线程模型。公开方法用 Javadoc 说明调用约定及适用的参数、返回值和异常。内部辅助方法和测试方法用普通注释说明用途。业务步骤在对应代码前用 `//` 解释部分读写、缓冲区切换、任务交接、关闭竞态和错误恢复。

## Risks / Trade-offs

- 平台线程随连接数增加而消耗资源。经典版本用于小规模对照。
- 工作池积压可能拖累 I/O。采用有界任务队列，拒绝时关闭对应连接并保留其他连接的处理能力。
- 并发测试受调度影响。使用回环地址、临时端口、同步信号和有界等待，避免依赖固定休眠。

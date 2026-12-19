package org.example.simple.nio.reactor;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.SelectionKey;
import java.nio.channels.SocketChannel;
import java.util.concurrent.Executor;

/**
 * 每个连接一个状态机（参考第 17、22 页）。兴趣集表示下一步动作：
 * OP_READ 收取一块数据，0 等待工作结果，OP_WRITE 写完该块后重新监听读事件。
 */
final class Handler implements Reactor.Event {
    private final Reactor owner;
    private final SelectionKey key;
    private final SocketChannel socket;
    private final Executor workers;
    private final ByteBuffer buffer = ByteBuffer.allocate(8192);

    // 将连接、选择键和缓冲区绑定到所属 Reactor，工作池为空时同步处理。
    Handler(Reactor owner, SelectionKey key, SocketChannel socket, Executor workers) {
        this.owner = owner;
        this.key = key;
        this.socket = socket;
        this.workers = workers;
    }

    /**
     * 根据当前就绪事件推进一次连接状态。
     *
     * @throws IOException 通道读写失败，由事件循环关闭该连接
     */
    @Override
    public void handle() throws IOException {
        if (key.isReadable()) {
            read();
        } else if (key.isWritable()) {
            write();
        }
    }

    // 读取一块数据，按服务模型选择直接写回或提交工作线程处理。
    private void read() throws IOException {
        int count = socket.read(buffer);
        if (count < 0) {
            // 只有上一块已写完才重新读，因此遇到 EOF 时没有尚未回写的字节。
            socket.close();
            return;
        }
        if (count == 0) {
            return;
        }
        // 将写入位置设为可读上限，避免带出上一次回显残留的字节。
        buffer.flip();
        if (workers == null) {
            // 单线程版本直接复用读缓冲区，避免复制。flip 后可读区正好是回显内容。
            write();
            return;
        }

        // 每个连接最多一个在途任务。工作线程只看独立快照，不触碰键或通道。
        key.interestOps(0);
        byte[] request = new byte[count];
        buffer.get(request);
        workers.execute(() -> {
            // 回显的业务处理是原样复制。实际服务可在这里进行解码、计算和编码。
            byte[] response = request.clone();
            owner.submit(() -> complete(response));
        });
    }

    // 在所属事件线程接收工作结果，并将连接切换到待写状态。
    private void complete(byte[] response) {
        // 任务结束时服务可能已经停止。只有所属 Reactor 能恢复写兴趣。
        if (key.isValid()) {
            buffer.clear();
            buffer.put(response).flip();
            key.interestOps(SelectionKey.OP_WRITE);
        }
    }

    // 尝试写出当前数据块，根据剩余字节决定下次监听读事件还是写事件。
    private void write() throws IOException {
        socket.write(buffer);
        if (buffer.hasRemaining()) {
            // 短写或零写时保留 position，下次可写时续传，避免循环重试占满 CPU。
            key.interestOps(SelectionKey.OP_WRITE);
        } else {
            // 通道通常一直可写。清除写兴趣可避免没有数据时反复收到通知。
            buffer.clear();
            key.interestOps(SelectionKey.OP_READ);
        }
    }
}

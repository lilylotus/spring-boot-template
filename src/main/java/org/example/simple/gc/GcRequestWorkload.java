package org.example.simple.gc;

import java.lang.ref.Reference;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;
import java.util.SplittableRandom;

/**
 * 模拟单个工作线程上的请求分配和响应缓存，供命令行测量及 HTTP 压测复用。
 * <p>
 * 输入和中间结果随请求结束而失去强引用。少量响应跨多个请求存活，用于模拟有界业务缓存。
 * 实例包含可变的随机序列和缓存，各并发工作线程应使用各自的实例。
 */
public final class GcRequestWorkload {

    private static final int RETAIN_INTERVAL = 32;
    private static final int CACHE_CAPACITY = 64;

    private final int maxBufferBytes;
    private final Deque<byte[]> responses = new ArrayDeque<>(CACHE_CAPACITY);
    private SplittableRandom random;
    private long completedRequests;

    /**
     * 创建带有固定缓冲区大小上限和初始随机序列的请求负载。
     *
     * @param maxBufferBytes 单个模拟缓冲区字节数上限，范围为 1 到 65536
     * @param seed 数据生成种子
     * @throws IllegalArgumentException 当缓冲区大小上限超出允许范围时抛出
     */
    public GcRequestWorkload(int maxBufferBytes, long seed) {
        if (maxBufferBytes < 1 || maxBufferBytes > 65_536) {
            throw new IllegalArgumentException("缓冲区上限须在 1 到 65536 字节之间");
        }
        this.maxBufferBytes = maxBufferBytes;
        resetSequence(seed);
    }

    /** 设置阶段的随机序列起点，并保留预热形成的缓存和连续请求计数。 */
    void resetSequence(long seed) {
        random = new SplittableRandom(seed);
    }

    /**
     * 执行一次输入生成、中间处理和响应构造，按请求序号保留少量响应。
     *
     * @return 响应数据的校验值，调用方可消费该值而无需持有响应缓冲区
     */
    public int processRequest() {
        byte[] input = new byte[nextSize()];
        random.nextBytes(input);
        byte[] processing = Arrays.copyOf(input, nextSize());
        processing[processing.length - 1] ^= (byte) random.nextInt();
        byte[] response = Arrays.copyOf(processing, nextSize());
        int checksum = Arrays.hashCode(response);
        // 固定采样比例和缓存容量，让响应跨请求存活，同时限制长时间压测的存活集。
        if (++completedRequests % RETAIN_INTERVAL == 0) {
            retainResponse(responses, response);
        }
        // 将三个缓冲区的可达范围延续至请求尾部，模拟请求完成前同时持有这些数据。
        Reference.reachabilityFence(input);
        Reference.reachabilityFence(processing);
        Reference.reachabilityFence(response);
        return checksum;
    }

    /** 按先进先出顺序保留响应，容量已满时先释放最早条目的缓存引用。 */
    static void retainResponse(Deque<byte[]> responses, byte[] response) {
        if (responses.size() == CACHE_CAPACITY) {
            responses.removeFirst();
        }
        responses.addLast(response);
    }

    /** 各阶段缓冲区分别取样，最小长度为一个字节。 */
    private int nextSize() {
        return random.nextInt(maxBufferBytes) + 1;
    }
}

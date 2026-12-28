package org.example.simple.gc;

import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * 编排命令行模式的预热、定量测量和指标汇总。
 * 同一轮实验复用工作线程池和各任务的负载实例，让预热形成的缓存进入正式阶段。
 */
final class GcProbeMeasurement {

    private GcProbeMeasurement() {
    }

    /**
     * 完成一轮固定请求量实验，并采集正式测量前后的 JVM 快照。
     *
     * @param options 已校验的命令行配置
     * @return 正式阶段报告，包含请求统计和两端的 JVM 快照
     * @throws InterruptedException 当等待工作任务时收到中断
     * @throws ExecutionException 当工作任务执行失败
     */
    static Report run(GcProbeOptions options) throws InterruptedException, ExecutionException {
        try (ExecutorService executor = Executors.newFixedThreadPool(options.threads())) {
            List<GcRequestWorkload> workloads = new ArrayList<>(options.threads());
            for (int index = 0; index < options.threads(); index++) {
                workloads.add(new GcRequestWorkload(options.maxBufferBytes(), options.seed() + index));
            }
            if (options.warmupRequests() > 0) {
                runPhase(executor, workloads, options.warmupRequests(), options.seed(), false);
            }
            // 正式阶段独立播种，让其数据序列不随预热请求数变化。
            Snapshot before = Snapshot.capture();
            Phase phase = runPhase(executor, workloads, options.requests(), ~options.seed(), true);
            return new Report(phase, before, Snapshot.capture());
        }
    }

    /**
     * 分配阶段请求量，同步启动工作任务，并在停止计时后合并直方图。
     *
     * @param executor 同一轮实验复用的工作线程池
     * @param workloads 各工作任务独占的请求负载
     * @param total 阶段请求总数
     * @param seed 用于派生各工作任务随机序列的阶段种子
     * @param measure 是否记录单次请求的处理延迟
     * @return 本阶段已完成请求及其统计
     * @throws InterruptedException 当阶段协调线程收到中断
     * @throws ExecutionException 当任一工作任务执行失败
     */
    private static Phase runPhase(
            ExecutorService executor, List<GcRequestWorkload> workloads, int total, long seed, boolean measure)
            throws InterruptedException, ExecutionException {
        CountDownLatch ready = new CountDownLatch(workloads.size());
        CountDownLatch start = new CountDownLatch(1);
        List<Future<WorkerResult>> futures = new ArrayList<>(workloads.size());
        try {
            for (int index = 0; index < workloads.size(); index++) {
                GcRequestWorkload workload = workloads.get(index);
                workload.resetSequence(seed + index);
                int requests = requestsForWorker(total, workloads.size(), index);
                futures.add(executor.submit(() -> {
                    ready.countDown();
                    start.await();
                    return runWorker(workload, requests, measure);
                }));
            }
            // 等所有任务就绪再打开起跑闸门，避免把线程创建和任务提交计入测量吞吐量。
            ready.await();
            long startNanos = System.nanoTime();
            start.countDown();
            int completed = 0;
            long checksum = 0;
            List<WorkerResult> results = new ArrayList<>(futures.size());
            for (Future<WorkerResult> future : futures) {
                WorkerResult result = future.get();
                completed += result.requests();
                checksum += result.checksum();
                results.add(result);
            }
            long elapsedNanos = System.nanoTime() - startNanos;
            LatencyHistogram latency = new LatencyHistogram();
            for (WorkerResult result : results) {
                latency.merge(result.latency());
            }
            return new Phase(completed, checksum, elapsedNanos, latency);
        } catch (InterruptedException | ExecutionException | RuntimeException e) {
            // 阶段失败时取消已提交任务，避免在退出测量后继续制造分配负载。
            futures.forEach(future -> future.cancel(true));
            throw e;
        } finally {
            start.countDown();
        }
    }

    /** 先均分请求，再把余数逐个分配给编号靠前的工作任务。 */
    static int requestsForWorker(int total, int workers, int index) {
        return total / workers + (index < total % workers ? 1 : 0);
    }

    /** 依次执行本任务的请求，在请求边界响应取消，并在正式阶段采集处理延迟。 */
    private static WorkerResult runWorker(GcRequestWorkload workload, int requests, boolean measure)
            throws InterruptedException {
        LatencyHistogram latency = new LatencyHistogram();
        long checksum = 0;
        for (int index = 0; index < requests; index++) {
            if (Thread.currentThread().isInterrupted()) {
                throw new InterruptedException("请求负载已中断");
            }
            long start = measure ? System.nanoTime() : 0;
            checksum += workload.processRequest();
            if (measure) {
                latency.record(System.nanoTime() - start);
            }
        }
        return new WorkerResult(requests, checksum, latency);
    }

    /** 单个工作任务完成后提交的请求数、校验和和直方图。 */
    private record WorkerResult(int requests, long checksum, LatencyHistogram latency) {
    }

    /** 单阶段汇总数据，耗时使用同一单调时钟，单位为纳秒。 */
    record Phase(int requests, long checksum, long elapsedNanos, LatencyHistogram latency) {

        /** 按阶段总耗时计算每秒完成的请求数。 */
        double throughput() {
            return requests * 1_000_000_000.0 / Math.max(elapsedNanos, 1);
        }
    }

    /** 正式阶段的负载统计与测量开始前、结束后的 JVM 快照。 */
    record Report(Phase phase, Snapshot before, Snapshot after) {
    }

    /** 采样时刻的堆使用量、已提交量、上限和各个收集器的累计指标，堆容量以字节为单位。 */
    record Snapshot(long heapUsed, long heapCommitted, long heapMax, Map<String, Collector> collectors) {

        /** 读取 JVM 管理接口的堆快照及按名称索引的收集器计数。 */
        static Snapshot capture() {
            var heap = ManagementFactory.getMemoryMXBean().getHeapMemoryUsage();
            Map<String, Collector> collectors = new LinkedHashMap<>();
            for (GarbageCollectorMXBean bean : ManagementFactory.getGarbageCollectorMXBeans()) {
                collectors.put(bean.getName(), new Collector(bean.getCollectionCount(), bean.getCollectionTime()));
            }
            return new Snapshot(heap.getUsed(), heap.getCommitted(), heap.getMax(), collectors);
        }
    }

    /** 收集器报告的回收次数和累计耗时，耗时以毫秒为单位，负值表示指标不可用。 */
    record Collector(long count, long timeMillis) {

        /** 分别计算次数和耗时增量，各指标独立保留不可用状态。 */
        Collector since(Collector before) {
            return new Collector(increase(before.count, count), increase(before.timeMillis, timeMillis));
        }

        /** 前值缺失或后值小于前值时，返回不可用标记。 */
        private static long increase(long before, long after) {
            return before < 0 || after < before ? -1 : after - before;
        }
    }
}

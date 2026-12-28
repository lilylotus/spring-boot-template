package org.example.simple.gc;

import java.io.IOException;
import java.io.PrintStream;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;

import org.example.simple.gc.GcProbeMeasurement.Collector;
import org.example.simple.gc.GcProbeMeasurement.Report;

/**
 * 垃圾回收调优验证的独立进程入口。
 * 命令行模式自行生成固定请求量并输出报告，HTTP 模式持续接收外部压测请求。
 */
public final class GcTuningProbe {

    private static final long MEBIBYTE = 1024L * 1024;

    private GcTuningProbe() {
    }

    /**
     * 启动指定模式，并将参数错误或运行失败转换成非零的进程退出码。
     *
     * @param args 启动选项，单独传入 {@code --help} 时输出用法
     */
    public static void main(String[] args) {
        int status = run(args, System.out, System.err);
        if (status != 0) {
            System.exit(status);
        }
    }

    /**
     * 校验参数并执行所选模式，通过给定的输出流报告结果。
     *
     * @param args 启动选项
     * @param out 用法、配置和测量报告的输出流
     * @param err 参数错误和运行异常的输出流
     * @return 成功时返回 0，参数错误时返回 2，中断或运行失败时返回 1
     */
    static int run(String[] args, PrintStream out, PrintStream err) {
        if (args.length == 1 && "--help".equals(args[0])) {
            out.print(GcProbeOptions.USAGE);
            return 0;
        }
        try {
            GcProbeOptions options = GcProbeOptions.parse(args);
            if (options.http()) {
                runHttp(options, out);
            } else {
                out.printf("模式=命令行 工作线程=%d 预热请求=%d 目标测量请求=%d 缓冲区上限=%d 字节 随机种子=%d%n",
                        options.threads(), options.warmupRequests(), options.requests(),
                        options.maxBufferBytes(), options.seed());
                printReport(out, GcProbeMeasurement.run(options));
            }
            return 0;
        } catch (IllegalArgumentException e) {
            err.println("参数错误：" + e.getMessage());
            err.print(GcProbeOptions.USAGE);
            return 2;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            err.println("垃圾回收调优验证已中断");
            return 1;
        } catch (ExecutionException | IOException e) {
            err.println("垃圾回收调优验证失败：" + e.getMessage());
            return 1;
        }
    }

    /** 启动外部压测入口并保持进程运行，将服务关闭与进程终止关联。 */
    private static void runHttp(GcProbeOptions options, PrintStream out) throws IOException, InterruptedException {
        try (GcProbeHttpServer server = GcProbeHttpServer.start(options)) {
            Thread shutdown = Thread.ofPlatform().unstarted(server::close);
            Runtime.getRuntime().addShutdownHook(shutdown);
            try {
                out.printf("模式=HTTP 监听地址=%s 端口=%d 工作线程=%d 等待队列容量=%d 缓冲区上限=%d 字节 随机种子=%d%n",
                        options.host(), server.port(), options.threads(), server.queueCapacity(),
                        options.maxBufferBytes(), options.seed());
                out.println("压测接口：GET /gc/workload");
                new CountDownLatch(1).await();
            } finally {
                Runtime.getRuntime().removeShutdownHook(shutdown);
            }
        }
    }

    /** 格式化正式阶段的负载指标、堆快照和各收集器的累计指标差值。 */
    private static void printReport(PrintStream out, Report report) {
        var phase = report.phase();
        var latency = phase.latency();
        out.printf(Locale.ROOT, "正式测量请求=%d 耗时=%.3f 秒 吞吐量=%.2f 请求/秒 校验和=%d%n",
                phase.requests(), phase.elapsedNanos() / 1_000_000_000.0, phase.throughput(), phase.checksum());
        out.printf(Locale.ROOT, "请求处理延迟 P50=%.3f ms P95=%.3f ms P99=%.3f ms（估算）%n",
                latency.percentile(50) / 1_000_000.0, latency.percentile(95) / 1_000_000.0,
                latency.percentile(99) / 1_000_000.0);
        var before = report.before();
        var after = report.after();
        out.printf("堆已用（测量前→测量后）=%s→%s 测量后已提交=%s 最大堆=%s%n",
                heapSize(before.heapUsed()), heapSize(after.heapUsed()),
                heapSize(after.heapCommitted()), heapSize(after.heapMax()));
        after.collectors().forEach((name, current) -> {
            Collector delta = current.since(before.collectors().getOrDefault(name, new Collector(-1, -1)));
            out.printf("收集器=%s 回收次数增量=%s 累计耗时增量=%s%n", name,
                    delta.count() < 0 ? "不可用" : Long.toString(delta.count()),
                    delta.timeMillis() < 0 ? "不可用" : delta.timeMillis() + " ms");
        });
    }

    /** 将字节数换算为 MiB，负值按 JVM 指标不可用处理。 */
    private static String heapSize(long bytes) {
        return bytes < 0 ? "不可用" : String.format(Locale.ROOT, "%.2f MiB", (double) bytes / MEBIBYTE);
    }

}

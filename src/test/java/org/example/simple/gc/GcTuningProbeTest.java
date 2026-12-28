package org.example.simple.gc;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 验证命令行配置、共用请求负载和正式测量的统计口径。 */
class GcTuningProbeTest {

    /** 验证默认命令行参数及 HTTP 模式的显式覆盖项。 */
    @Test
    void parsesDefaultsAndHttpOptions() {
        var defaults = GcProbeOptions.parse(new String[0]);
        assertFalse(defaults.http());
        assertEquals(4, defaults.threads());
        assertEquals(20_000, defaults.warmupRequests());
        assertEquals(100_000, defaults.requests());
        assertEquals(4096, defaults.maxBufferBytes());
        assertEquals(42L, defaults.seed());

        var http = GcProbeOptions.parse(new String[]{"--mode=http", "--port=0", "--seed=-1"});
        assertTrue(http.http());
        assertEquals("127.0.0.1", http.host());
        assertEquals(0, http.port());
        assertEquals(-1L, http.seed());
    }

    /** 验证无效参数在生成负载前被拒绝，并附有用法和对应退出码。 */
    @Test
    void rejectsInvalidOptionsBeforeStartingWork() {
        for (String arg : new String[]{"--threads=0", "--seed=abc", "--requests=0", "--unknown=1", "--mode=invalid"}) {
            assertThrows(IllegalArgumentException.class, () -> GcProbeOptions.parse(new String[]{arg}));
        }
        assertThrows(IllegalArgumentException.class,
                () -> GcProbeOptions.parse(new String[]{"--threads=1", "--threads=2"}));
        var out = new ByteArrayOutputStream();
        var err = new ByteArrayOutputStream();
        try (var stdout = new PrintStream(out, true, StandardCharsets.UTF_8);
                var stderr = new PrintStream(err, true, StandardCharsets.UTF_8)) {
            assertEquals(2, GcTuningProbe.run(new String[]{"--threads=0"}, stdout, stderr));
            assertEquals(0, out.size());
            assertTrue(err.toString(StandardCharsets.UTF_8).contains("参数错误"));
            assertTrue(err.toString(StandardCharsets.UTF_8).contains("用法"));
        }
    }

    /** 验证请求总数无法整除时，工作任务仍能均衡分配且保留总量。 */
    @Test
    void distributesUnevenRequestCountsWithoutLosingRequests() {
        int[] counts = IntStream.range(0, 4)
                .map(index -> GcProbeMeasurement.requestsForWorker(7, 4, index))
                .toArray();
        assertArrayEquals(new int[]{2, 2, 2, 1}, counts);
    }

    /** 验证同种子和同缓冲区配置会生成相同的请求校验值序列。 */
    @Test
    void generatesRepeatableRequests() {
        var first = new GcRequestWorkload(256, 17);
        var second = new GcRequestWorkload(256, 17);
        for (int index = 0; index < 100; index++) {
            assertEquals(first.processRequest(), second.processRequest());
        }
    }

    /** 验证加入第 65 份响应时只淘汰最早插入的条目。 */
    @Test
    void evictsTheOldestCachedResponse() {
        var cache = new ArrayDeque<byte[]>();
        byte[] first = {1};
        byte[] second = {2};
        GcRequestWorkload.retainResponse(cache, first);
        GcRequestWorkload.retainResponse(cache, second);
        for (int index = 2; index < 64; index++) {
            GcRequestWorkload.retainResponse(cache, new byte[1]);
        }
        assertSame(first, cache.getFirst());
        byte[] latest = {3};
        GcRequestWorkload.retainResponse(cache, latest);
        assertEquals(64, cache.size());
        assertSame(second, cache.getFirst());
        assertSame(latest, cache.getLast());
    }

    /** 对比启用和关闭预热的运行，验证正式阶段只统计测量请求且数据序列一致。 */
    @Test
    void keepsWarmupOutOfMeasurementRequestCountAndChecksum() throws Exception {
        var withWarmup = GcProbeOptions.parse(new String[]{
                "--threads=4", "--warmup-requests=149", "--requests=101", "--max-buffer-bytes=64"});
        var withoutWarmup = GcProbeOptions.parse(new String[]{
                "--threads=4", "--warmup-requests=0", "--requests=101", "--max-buffer-bytes=64"});
        var warm = GcProbeMeasurement.run(withWarmup).phase();
        var cold = GcProbeMeasurement.run(withoutWarmup).phase();
        assertEquals(101, warm.requests());
        assertEquals(cold.checksum(), warm.checksum());
        assertTrue(warm.latency().percentile(50) > 0);
        assertTrue(warm.throughput() > 0);
    }

    /** 验证跨任务合并样本后，分位数返回相应子桶的上界。 */
    @Test
    void mergesLatencySamplesAndFindsPercentiles() {
        var first = new LatencyHistogram();
        var second = new LatencyHistogram();
        for (int index = 0; index < 50; index++) {
            first.record(8);
            second.record(index < 45 ? 16 : 64);
        }
        first.merge(second);
        assertEquals(8, first.percentile(50));
        assertEquals(17, first.percentile(95));
        assertEquals(71, first.percentile(99));
    }

    /** 验证单项 GC 指标缺失时仍可计算另一项有效指标。 */
    @Test
    void reportsUnavailableCollectorMetricsIndependently() {
        var before = new GcProbeMeasurement.Collector(-1, 30);
        var after = new GcProbeMeasurement.Collector(12, 45);
        assertEquals(new GcProbeMeasurement.Collector(-1, 15), after.since(before));
        assertEquals(new GcProbeMeasurement.Collector(-1, -1), before.since(after));
    }
}

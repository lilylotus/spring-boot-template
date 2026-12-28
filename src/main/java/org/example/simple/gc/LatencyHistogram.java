package org.example.simple.gc;

/**
 * 以固定空间统计请求处理延迟。短延迟使用更细的桶，较长延迟使用随数量级增长的桶宽。
 * 每个工作任务独立记录样本，任务结束后按桶合并，以免在请求路径上争用共享计数器。
 */
final class LatencyHistogram {

    private static final int SUB_BUCKETS = 8;

    private final long[] counts = new long[Long.SIZE * SUB_BUCKETS];
    private long total;

    /** 记录一次纳秒级延迟，将零计时差归入最小桶。 */
    void record(long nanos) {
        long value = Math.max(nanos, 1);
        int exponent = Long.SIZE - 1 - Long.numberOfLeadingZeros(value);
        // 最高有效位定位二次幂区间，再用较高的三个偏移位选择最多八个子桶。
        int shift = Math.max(0, exponent - 3);
        int subBucket = (int) ((value - (1L << exponent)) >>> shift);
        counts[exponent * SUB_BUCKETS + subBucket]++;
        total++;
    }

    /** 合并已完成任务的同布局直方图，保留整体样本分布。 */
    void merge(LatencyHistogram other) {
        for (int index = 0; index < counts.length; index++) {
            counts[index] += other.counts[index];
        }
        total += other.total;
    }

    /**
     * 按最近秩定位给定分位数所在的桶。
     *
     * @param percent 分位数，取值为 1 到 100
     * @return 命中桶的纳秒上界作为估算值，直方图为空时返回零
     */
    long percentile(int percent) {
        if (total == 0) {
            return 0;
        }
        long rank = (total * percent + 99) / 100;
        long cumulative = 0;
        for (int index = 0; index < counts.length; index++) {
            cumulative += counts[index];
            if (cumulative >= rank) {
                int exponent = index / SUB_BUCKETS;
                int subBucket = index % SUB_BUCKETS;
                long width = 1L << Math.max(0, exponent - 3);
                return (1L << exponent) + subBucket * width + (width - 1);
            }
        }
        throw new IllegalStateException("延迟直方图计数不一致");
    }
}

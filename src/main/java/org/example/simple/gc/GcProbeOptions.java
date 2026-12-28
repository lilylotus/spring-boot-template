package org.example.simple.gc;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 保存启动前校验过的运行模式及负载参数。
 *
 * @param http 是否由外部 HTTP 请求驱动负载
 * @param threads 并发工作线程数
 * @param warmupRequests 命令行所有线程的预热请求总数，零表示跳过预热
 * @param requests 命令行所有线程的正式测量请求总数
 * @param maxBufferBytes 单个模拟缓冲区的字节数上限
 * @param seed 用于派生各工作线程数据序列的种子
 * @param host HTTP 监听地址
 * @param port HTTP 监听端口，零表示由系统分配
 */
record GcProbeOptions(
        boolean http, int threads, int warmupRequests, int requests, int maxBufferBytes, long seed,
        String host, int port) {

    static final String USAGE = """
            用法：java [JVM 参数] -cp build/classes/java/main org.example.simple.gc.GcTuningProbe [选项]
              --mode=cli|http               运行模式，默认 cli
              --threads=1..32               工作线程数，默认 4
              --max-buffer-bytes=1..65536   单个模拟缓冲区的字节上限，默认 4096
              --seed=整数                   随机种子，默认 42
              --warmup-requests=0..10000000 命令行预热请求总数，默认 20000
              --requests=1..10000000        命令行测量请求总数，默认 100000
              --host=地址                   HTTP 监听地址，默认 127.0.0.1
              --port=0..65535               HTTP 监听端口，默认 8080，0 表示自动分配
              --help                       显示用法
            """;

    /**
     * 解析键值选项，按模式补充默认值并统一检查取值范围。
     *
     * @param args 以 {@code --名称=值} 形式提供的选项
     * @return 可供命令行或 HTTP 入口直接使用的配置
     * @throws IllegalArgumentException 当选项格式、取值或模式归属无效时抛出
     */
    static GcProbeOptions parse(String[] args) {
        Map<String, String> values = new LinkedHashMap<>();
        for (String arg : args) {
            int separator = arg.indexOf('=');
            if (!arg.startsWith("--") || separator <= 2 || separator == arg.length() - 1) {
                throw new IllegalArgumentException("选项须使用 --名称=值：" + arg);
            }
            String name = arg.substring(2, separator);
            if (values.putIfAbsent(name, arg.substring(separator + 1)) != null) {
                throw new IllegalArgumentException("重复选项：--" + name);
            }
        }
        String mode = take(values, "mode", "cli");
        boolean http = switch (mode) {
            case "cli" -> false;
            case "http" -> true;
            default -> throw new IllegalArgumentException("--mode 须为 cli 或 http");
        };
        int threads = integer(values, "threads", 4, 1, 32);
        int maxBufferBytes = integer(values, "max-buffer-bytes", 4096, 1, 65536);
        long seed = number(take(values, "seed", "42"), "seed");
        int warmup = 0;
        int requests = 0;
        String host = "127.0.0.1";
        int port = 8080;
        if (http) {
            host = take(values, "host", host);
            if (host.isBlank()) {
                throw new IllegalArgumentException("--host 须为非空地址");
            }
            port = integer(values, "port", port, 0, 65535);
        } else {
            warmup = integer(values, "warmup-requests", 20_000, 0, 10_000_000);
            requests = integer(values, "requests", 100_000, 1, 10_000_000);
        }
        if (!values.isEmpty()) {
            throw new IllegalArgumentException("当前模式不支持的选项：--" + values.keySet().iterator().next());
        }
        return new GcProbeOptions(http, threads, warmup, requests, maxBufferBytes, seed, host, port);
    }

    /** 读取并移除已识别的选项，使剩余键可用于检测拼写错误及模式不匹配。 */
    private static String take(Map<String, String> values, String name, String defaultValue) {
        String value = values.remove(name);
        return value == null ? defaultValue : value;
    }

    /** 先以长整型解析并检查闭区间，再安全地缩窄为整型。 */
    private static int integer(Map<String, String> values, String name, int defaultValue, int min, int max) {
        long value = number(take(values, name, Integer.toString(defaultValue)), name);
        if (value < min || value > max) {
            throw new IllegalArgumentException("--%s 须在 %d 到 %d 之间".formatted(name, min, max));
        }
        return (int) value;
    }

    /** 解析有符号整数，并在错误消息中指出具体选项。 */
    private static long number(String value, String name) {
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("--" + name + " 须为整数", e);
        }
    }
}

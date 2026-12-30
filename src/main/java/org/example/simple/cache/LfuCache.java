package org.example.simple.cache;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;

/**
 * 固定容量的最少使用缓存。淘汰时先比较访问次数，同频时选择最久未访问的条目。
 * 实例由单线程使用，跨线程共享时由调用方统一同步。
 *
 * @param <K> 键类型
 * @param <V> 值类型
 */
public final class LfuCache<K, V> {

    private final int capacity;
    private final Map<K, Entry<V>> entries = new HashMap<>();
    /** 每个频次桶按最久未访问到最近访问排列键。 */
    private final Map<Long, LinkedHashSet<K>> buckets = new HashMap<>();
    /** 缓存存在条目时，用于直接找到最低频次桶。 */
    private long minFrequency;

    /**
     * 创建空缓存。
     *
     * @param capacity 最大条目数
     * @throws IllegalArgumentException 容量小于等于零时抛出
     */
    public LfuCache(int capacity) {
        if (capacity <= 0) {
            throw new IllegalArgumentException("缓存容量必须为正数");
        }
        this.capacity = capacity;
    }

    /**
     * 读取缓存值，命中时增加访问次数并刷新同频顺序。
     *
     * @param key 缓存键
     * @return 缓存值，未命中时返回 {@code null}
     * @throws NullPointerException 键为空时抛出
     */
    public V get(K key) {
        Entry<V> entry = entries.get(Objects.requireNonNull(key, "缓存键不能为空"));
        if (entry == null) {
            return null;
        }
        recordAccess(key, entry);
        return entry.value;
    }

    /**
     * 写入或覆盖缓存值。新键的访问次数从 1 开始，覆盖计为一次访问。
     *
     * @param key 缓存键
     * @param value 缓存值
     * @return 被覆盖的旧值，写入新键时返回 {@code null}
     * @throws NullPointerException 键或值为空时抛出
     */
    public V put(K key, V value) {
        Objects.requireNonNull(key, "缓存键不能为空");
        Objects.requireNonNull(value, "缓存值不能为空");
        Entry<V> entry = entries.get(key);
        if (entry != null) {
            V previous = entry.value;
            entry.value = value;
            recordAccess(key, entry);
            return previous;
        }
        if (entries.size() == capacity) {
            evictLeastFrequentlyUsed();
        }
        entries.put(key, new Entry<>(value));
        buckets.computeIfAbsent(1L, frequency -> new LinkedHashSet<>()).add(key);
        // 每次插入新键都会重新建立频次为 1 的最低频桶。
        minFrequency = 1;
        return null;
    }

    /**
     * 返回当前缓存的条目数。
     *
     * @return 条目数
     */
    public int size() {
        return entries.size();
    }

    /** 将访问过的键移到目标频次桶末尾，并在最低频桶变空时推进最低频次。 */
    private void recordAccess(K key, Entry<V> entry) {
        long previousFrequency = entry.frequency;
        LinkedHashSet<K> previousBucket = buckets.get(previousFrequency);
        previousBucket.remove(key);
        // 频次达到上限后继续刷新桶内顺序，避免加一回绕。
        if (entry.frequency < Long.MAX_VALUE) {
            entry.frequency++;
        }
        if (previousBucket.isEmpty()) {
            buckets.remove(previousFrequency);
            if (minFrequency == previousFrequency) {
                // 条目最多提升一级且原最低频桶已空，目标频次即为新下界。
                minFrequency = entry.frequency;
            }
        }
        buckets.computeIfAbsent(entry.frequency, frequency -> new LinkedHashSet<>()).add(key);
    }

    /** 从最低频桶头部淘汰一个键，清理空桶并释放对应的值。 */
    private void evictLeastFrequentlyUsed() {
        LinkedHashSet<K> bucket = buckets.get(minFrequency);
        entries.remove(bucket.removeFirst());
        if (bucket.isEmpty()) {
            buckets.remove(minFrequency);
        }
    }

    /** 按键索引的值和访问次数，新条目从一次访问开始。 */
    private static final class Entry<V> {

        private V value;
        private long frequency = 1;

        /** 创建已记录首次写入的条目。 */
        private Entry(V value) {
            this.value = value;
        }
    }
}

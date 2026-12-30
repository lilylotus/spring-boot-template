package org.example.simple.cache;

import java.util.LinkedHashMap;
import java.util.Objects;

/**
 * 固定容量的最近最少使用缓存。读取命中和写入会将对应键更新为最近访问项。
 * 实例由单线程使用，跨线程共享时由调用方统一同步。
 *
 * @param <K> 键类型
 * @param <V> 值类型
 */
public final class LruCache<K, V> {

    private final int capacity;
    private final LinkedHashMap<K, V> entries = new LinkedHashMap<>(16, 0.75f, true);

    /**
     * 创建空缓存。
     *
     * @param capacity 最大条目数
     * @throws IllegalArgumentException 容量小于等于零时抛出
     */
    public LruCache(int capacity) {
        if (capacity <= 0) {
            throw new IllegalArgumentException("缓存容量必须为正数");
        }
        this.capacity = capacity;
    }

    /**
     * 读取缓存值，命中时刷新访问顺序。
     *
     * @param key 缓存键
     * @return 缓存值，未命中时返回 {@code null}
     * @throws NullPointerException 键为空时抛出
     */
    public V get(K key) {
        return entries.get(Objects.requireNonNull(key, "缓存键不能为空"));
    }

    /**
     * 写入或覆盖缓存值。新增条目超出容量时淘汰最久未访问的条目。
     *
     * @param key 缓存键
     * @param value 缓存值
     * @return 被覆盖的旧值，写入新键时返回 {@code null}
     * @throws NullPointerException 键或值为空时抛出
     */
    public V put(K key, V value) {
        Objects.requireNonNull(key, "缓存键不能为空");
        Objects.requireNonNull(value, "缓存值不能为空");
        V previous = entries.put(key, value);
        if (entries.size() > capacity) {
            // 访问顺序从最久未访问到最近访问排列，淘汰时直接移除首项。
            entries.pollFirstEntry();
        }
        return previous;
    }

    /**
     * 返回当前缓存的条目数。
     *
     * @return 条目数
     */
    public int size() {
        return entries.size();
    }
}

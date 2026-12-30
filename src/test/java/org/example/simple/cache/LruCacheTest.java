package org.example.simple.cache;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** 验证 LRU 的访问顺序、固定容量和参数校验。 */
class LruCacheTest {

    /** 命中读取后，之前更晚写入的键可以成为淘汰对象。 */
    @Test
    void evictsLeastRecentlyReadOrWrittenEntry() {
        var cache = new LruCache<String, Integer>(2);
        assertNull(cache.put("A", 1));
        assertNull(cache.put("B", 2));
        assertEquals(1, cache.get("A"));

        cache.put("C", 3);

        assertNull(cache.get("B"));
        assertEquals(1, cache.get("A"));
        assertEquals(3, cache.get("C"));
        assertEquals(2, cache.size());
    }

    /** 覆盖返回旧值、保持容量，并将该键标记为最近访问。 */
    @Test
    void replacingEntryMakesItMostRecent() {
        var cache = new LruCache<String, Integer>(2);
        cache.put("A", 1);
        cache.put("B", 2);
        assertEquals(1, cache.put("A", 10));
        assertEquals(2, cache.size());

        cache.put("C", 3);

        assertNull(cache.get("B"));
        assertEquals(10, cache.get("A"));
    }

    /** 容量为 1 时可多次替换唯一条目。 */
    @Test
    void retainsOnlyLatestKeyWhenCapacityIsOne() {
        var cache = new LruCache<String, Integer>(1);
        assertEquals(0, cache.size());
        assertNull(cache.get("A"));
        cache.put("A", 1);
        cache.put("B", 2);
        cache.put("C", 3);

        assertNull(cache.get("A"));
        assertNull(cache.get("B"));
        assertEquals(3, cache.get("C"));
        assertEquals(1, cache.size());
    }

    /** 缺失和非法访问均不影响接下来的淘汰顺序。 */
    @Test
    void rejectsInvalidInputsWithoutChangingEvictionOrder() {
        assertThrows(IllegalArgumentException.class, () -> new LruCache<>(0));
        assertThrows(IllegalArgumentException.class, () -> new LruCache<>(-1));
        var cache = new LruCache<String, Integer>(2);
        cache.put("A", 1);
        cache.put("B", 2);

        assertNull(cache.get("X"));
        assertThrows(NullPointerException.class, () -> cache.get(null));
        assertThrows(NullPointerException.class, () -> cache.put(null, 4));
        assertThrows(NullPointerException.class, () -> cache.put("A", null));
        assertEquals(2, cache.size());
        cache.put("C", 3);

        assertNull(cache.get("A"));
        assertEquals(2, cache.get("B"));
        assertEquals(3, cache.get("C"));
    }
}

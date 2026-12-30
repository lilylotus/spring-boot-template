package org.example.simple.cache;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** 验证 LFU 的频次优先级、同频顺序和容量边界。 */
class LfuCacheTest {

    /** 较早访问的高频条目优先于较新的低频条目保留。 */
    @Test
    void evictsLowerFrequencyBeforeOlderAccess() {
        var cache = new LfuCache<String, Integer>(2);
        assertNull(cache.put("A", 1));
        assertEquals(1, cache.get("A"));
        cache.put("B", 2);

        cache.put("C", 3);

        assertNull(cache.get("B"));
        assertEquals(1, cache.get("A"));
        assertEquals(3, cache.get("C"));
        assertEquals(2, cache.size());
    }

    /** 覆盖计为一次访问，同频淘汰使用实际访问顺序。 */
    @Test
    void breaksFrequencyTiesByMostRecentAccess() {
        var cache = new LfuCache<String, Integer>(2);
        cache.put("A", 1);
        cache.put("B", 2);
        assertEquals(2, cache.put("B", 20));
        assertEquals(2, cache.size());
        assertEquals(1, cache.get("A"));
        cache.put("C", 3);

        assertNull(cache.get("B"));
        assertEquals(1, cache.get("A"));
        assertEquals(3, cache.get("C"));
    }

    /** 覆盖后的新值可读，且该键的频次会提升。 */
    @Test
    void overwritesValueAndRaisesFrequency() {
        var cache = new LfuCache<String, Integer>(2);
        cache.put("A", 1);
        assertEquals(1, cache.put("A", 10));
        cache.put("B", 2);
        cache.put("C", 3);

        assertNull(cache.get("B"));
        assertEquals(10, cache.get("A"));
    }

    /** 最低频桶变空后推进最低频次，插入新键后恢复到 1。 */
    @Test
    void updatesMinimumAfterPromotionAndInsertion() {
        var cache = new LfuCache<String, Integer>(2);
        cache.put("A", 1);
        cache.put("B", 2);
        cache.get("A");
        cache.get("A");
        cache.get("B");

        cache.put("C", 3);
        assertNull(cache.get("B"));
        cache.put("D", 4);

        assertNull(cache.get("C"));
        assertEquals(1, cache.get("A"));
        assertEquals(4, cache.get("D"));
        assertEquals(2, cache.size());
    }

    /** 容量为 1 时，即使唯一条目的访问次数较高也可被替换。 */
    @Test
    void replacesHighFrequencyEntryWhenCapacityIsOne() {
        var cache = new LfuCache<String, Integer>(1);
        assertEquals(0, cache.size());
        assertNull(cache.get("A"));
        cache.put("A", 1);
        assertEquals(1, cache.get("A"));
        cache.put("B", 2);
        cache.put("C", 3);

        assertNull(cache.get("A"));
        assertNull(cache.get("B"));
        assertEquals(3, cache.get("C"));
        assertEquals(1, cache.size());
    }

    /** 读取缺失键和传入非法参数均不改变同频键的淘汰顺序。 */
    @Test
    void rejectsInvalidInputsWithoutChangingEvictionOrder() {
        assertThrows(IllegalArgumentException.class, () -> new LfuCache<>(0));
        assertThrows(IllegalArgumentException.class, () -> new LfuCache<>(-1));
        var cache = new LfuCache<String, Integer>(2);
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

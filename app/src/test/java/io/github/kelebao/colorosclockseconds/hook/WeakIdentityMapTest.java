package io.github.kelebao.colorosclockseconds.hook;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** 对象身份集合的夹具测试：防止厂商视图覆写 equals 后再次导致旋转冻结。 */
public class WeakIdentityMapTest {

    private static final class EqualButDistinct {
        private final int id;

        EqualButDistinct(int id) {
            this.id = id;
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof EqualButDistinct && id == ((EqualButDistinct) other).id;
        }

        @Override
        public int hashCode() {
            return id;
        }
    }

    @Test
    public void mapDistinguishesEqualButDistinctInstances() {
        EqualButDistinct a = new EqualButDistinct(7);
        EqualButDistinct b = new EqualButDistinct(7);
        assertEquals(a, b);

        WeakIdentityMap<EqualButDistinct, String> map = new WeakIdentityMap<>();
        map.put(a, "old");
        assertFalse(map.containsKey(b));
        assertNull(map.get(b));
        map.put(b, "new");
        assertEquals(2, map.size());
        assertEquals("old", map.get(a));
        assertEquals("new", map.get(b));
        assertEquals("old", map.remove(a));
        assertEquals("new", map.get(b));
    }

    @Test
    public void setDistinguishesEqualButDistinctInstances() {
        EqualButDistinct a = new EqualButDistinct(9);
        EqualButDistinct b = new EqualButDistinct(9);

        WeakIdentitySet<EqualButDistinct> set = new WeakIdentitySet<>();
        assertTrue(set.add(a));
        assertFalse(set.contains(b));
        assertTrue(set.add(b));
        assertEquals(2, set.size());
        assertFalse(set.add(b));
        assertEquals(2, set.size());
        assertTrue(set.remove(a));
        assertTrue(set.contains(b));
    }
}

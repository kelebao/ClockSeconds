package io.github.kelebao.colorosclockseconds.hook;

import java.lang.ref.ReferenceQueue;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 以「对象身份」（==）为键的弱引用 Map。
 *
 * <p>厂商时钟类（如 ColorOS 的 Oplus StatClock）会覆写 {@code equals/hashCode}，导致
 * {@link java.util.WeakHashMap} 把「旋转后新建的时钟视图」误认为「旧视图」，从而
 * 复用旧定时器 / 跳过新视图配置。这里用 identityHashCode + 引用相等，避免该问题；
 * 键仍是弱引用，视图被回收后自动清理。
 */
final class WeakIdentityMap<K, V> {

    private final Map<Key<K>, V> map = new HashMap<>();
    private final ReferenceQueue<K> queue = new ReferenceQueue<>();

    private void expunge() {
        Object ref;
        while ((ref = queue.poll()) != null) {
            map.remove(ref);
        }
    }

    private Key<K> lookupKey(K key) {
        return new Key<>(key, null);
    }

    public synchronized V get(K key) {
        expunge();
        if (key == null) {
            return null;
        }
        return map.get(lookupKey(key));
    }

    public synchronized V put(K key, V value) {
        expunge();
        if (key == null) {
            return null;
        }
        return map.put(new Key<>(key, queue), value);
    }

    public synchronized V remove(K key) {
        expunge();
        if (key == null) {
            return null;
        }
        return map.remove(lookupKey(key));
    }

    public synchronized boolean containsKey(K key) {
        expunge();
        return key != null && map.containsKey(lookupKey(key));
    }

    public synchronized int size() {
        expunge();
        return map.size();
    }

    public synchronized void clear() {
        expunge();
        map.clear();
    }

    /** 当前仍存活的键快照（身份去重，弱引用已清空的项会被跳过）。 */
    public synchronized List<K> keys() {
        expunge();
        List<K> out = new ArrayList<>();
        for (Key<K> key : map.keySet()) {
            K value = key.get();
            if (value != null) {
                out.add(value);
            }
        }
        return out;
    }

    private static final class Key<K> extends WeakReference<K> {
        private final int hash;

        Key(K referent, ReferenceQueue<K> queue) {
            super(referent, queue);
            this.hash = System.identityHashCode(referent);
        }

        @Override
        public int hashCode() {
            return hash;
        }

        @Override
        public boolean equals(Object other) {
            if (this == other) {
                return true;
            }
            if (!(other instanceof Key)) {
                return false;
            }
            Object a = get();
            Object b = ((Key<?>) other).get();
            return a != null && a == b;
        }
    }
}

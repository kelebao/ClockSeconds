package io.github.kelebao.colorosclockseconds.hook;

import java.util.AbstractSet;
import java.util.Iterator;
import java.util.List;

/** 以对象身份（==）为键的弱引用 Set，语义同 {@link WeakIdentityMap}。 */
final class WeakIdentitySet<T> extends AbstractSet<T> {

    private final WeakIdentityMap<T, Boolean> map = new WeakIdentityMap<>();

    @Override
    public boolean add(T value) {
        if (value == null || map.containsKey(value)) {
            return false;
        }
        map.put(value, Boolean.TRUE);
        return true;
    }

    @Override
    public boolean remove(Object value) {
        return map.remove(cast(value)) != null;
    }

    @Override
    public boolean contains(Object value) {
        return map.containsKey(cast(value));
    }

    @Override
    public int size() {
        return map.size();
    }

    @Override
    public void clear() {
        map.clear();
    }

    @Override
    public Iterator<T> iterator() {
        // 快照迭代，避免调用方遍历时视图被回收 / 集合被并发修改。
        List<T> snapshot = map.keys();
        return snapshot.iterator();
    }

    @SuppressWarnings("unchecked")
    private T cast(Object value) {
        return (T) value;
    }
}

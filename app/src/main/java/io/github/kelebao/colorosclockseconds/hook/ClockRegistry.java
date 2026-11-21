package io.github.kelebao.colorosclockseconds.hook;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * 已接管时钟的注册表（纯 Java，可单元测试）。
 *
 * <p>只有分类器判定为可写（角色非 NONE、视图可见、有尺寸、文本是严格时钟）的视图才会进入；
 * 写入路径统一先问注册表，避免 {@code applySecondsToAllClocks} 把秒数写进隐藏占位、
 * 通知行时间戳或锁屏/AOD 时钟。
 */
public final class ClockRegistry {

    public static final class Entry {
        public final ClockRoleClassifier.Role role;
        public final int score;
        public final String reasons;
        public final long updatedAt;

        private Entry(ClockRoleClassifier.Role role, int score, String reasons, long updatedAt) {
            this.role = role;
            this.score = score;
            this.reasons = reasons;
            this.updatedAt = updatedAt;
        }
    }

    private static final Map<Object, Entry> ENTRIES = new WeakHashMap<>();

    private ClockRegistry() {
    }

    /** 记录一次分类结果；不可写的视图会从注册表移除。 */
    public static synchronized void record(Object view, ClockViewFacts facts,
            ClockTextParser.Parsed parsed, ClockRoleClassifier.Result result) {
        if (view == null) {
            return;
        }
        if (result == null || !result.writable || !result.role.isManaged()) {
            ENTRIES.remove(view);
            return;
        }
        ENTRIES.put(view, new Entry(result.role, result.score, result.reasonText(),
                System.currentTimeMillis()));
    }

    public static synchronized boolean isWritable(Object view) {
        return view != null && ENTRIES.containsKey(view);
    }

    public static synchronized ClockRoleClassifier.Role roleOf(Object view) {
        Entry e = view == null ? null : ENTRIES.get(view);
        return e == null ? ClockRoleClassifier.Role.NONE : e.role;
    }

    public static synchronized Entry entryOf(Object view) {
        return view == null ? null : ENTRIES.get(view);
    }

    public static synchronized void forget(Object view) {
        if (view != null) {
            ENTRIES.remove(view);
        }
    }

    public static synchronized int size() {
        return ENTRIES.size();
    }

    public static synchronized void clear() {
        ENTRIES.clear();
    }
}

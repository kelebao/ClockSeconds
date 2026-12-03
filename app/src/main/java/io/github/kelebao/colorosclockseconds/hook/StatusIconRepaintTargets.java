package io.github.kelebao.colorosclockseconds.hook;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

/**
 * G17/vc576: merge the pre-toggle painted row with the post-apply row.
 *
 * <p>Android View instances are identified by object identity, not by application equals(),
 * so the de-duplication set is identity-based. Keeping the pre-toggle entries prevents a
 * rebuilt row list from dropping a still-visible battery child before repaint.</p>
 */
public final class StatusIconRepaintTargets {
    private StatusIconRepaintTargets() {}

    /** Stable, identity-based union: previous first, then current; null entries are ignored. */
    public static <T> List<T> merge(List<T> previous, List<T> current) {
        Set<T> seen = Collections.newSetFromMap(new IdentityHashMap<T, Boolean>());
        List<T> out = new ArrayList<T>();
        if (previous != null) {
            for (T item : previous) {
                if (item != null && seen.add(item)) out.add(item);
            }
        }
        if (current != null) {
            for (T item : current) {
                if (item != null && seen.add(item)) out.add(item);
            }
        }
        return out;
    }
}

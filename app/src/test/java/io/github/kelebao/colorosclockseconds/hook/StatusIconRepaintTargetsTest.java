package io.github.kelebao.colorosclockseconds.hook;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.Test;

/** G17/vc576 guards: toggle repaint must keep the pre-switch battery view. */
public class StatusIconRepaintTargetsTest {

    @Test
    public void keepsPreviousBatteryThatVanishedFromRebuiltRow() {
        Object battery = new Object();
        Object wifi = new Object();
        List<Object> out = StatusIconRepaintTargets.merge(
                Arrays.asList(battery, wifi), Collections.singletonList(wifi));
        assertEquals(2, out.size());
        assertSame(battery, out.get(0));
        assertSame(wifi, out.get(1));
    }

    @Test
    public void keepsNewMembersAddedByRebuiltRow() {
        Object wifi = new Object();
        Object cell = new Object();
        List<Object> out = StatusIconRepaintTargets.merge(
                Collections.singletonList(wifi), Arrays.asList(wifi, cell));
        assertEquals(2, out.size());
        assertSame(wifi, out.get(0));
        assertSame(cell, out.get(1));
    }

    @Test
    public void emptyPreviousFallsBackToCurrent() {
        Object wifi = new Object();
        List<Object> out = StatusIconRepaintTargets.merge(
                Collections.emptyList(), Collections.singletonList(wifi));
        assertEquals(1, out.size());
        assertSame(wifi, out.get(0));
    }

    @Test
    public void identityNotEqualsAndNullsAreIgnored() {
        final class EqualToken {
            @Override public boolean equals(Object other) { return other instanceof EqualToken; }
            @Override public int hashCode() { return 1; }
        }
        EqualToken first = new EqualToken();
        EqualToken second = new EqualToken();
        List<Object> out = StatusIconRepaintTargets.merge(
                Arrays.asList(first, null, second), Arrays.asList(second, first));
        assertEquals(2, out.size());
        assertSame(first, out.get(0));
        assertSame(second, out.get(1));
    }
}

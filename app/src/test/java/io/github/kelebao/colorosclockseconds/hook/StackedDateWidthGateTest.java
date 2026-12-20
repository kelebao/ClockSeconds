package io.github.kelebao.colorosclockseconds.hook;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import io.github.kelebao.colorosclockseconds.ClockSecondsConfig;

/**
 * 年月日测宽桥门控：总开关关闭、或显秒关闭导致内容页隐藏时，不能继续撑宽。
 */
public class StackedDateWidthGateTest {

    private static final int DATE = ClockSecondsConfig.MARK_MODE_DATE;
    private static final int WEEKDAY = ClockSecondsConfig.MARK_MODE_WEEKDAY;

    @Test
    public void active_dateSlot_andVisible() {
        assertTrue(StackedDateWidthGate.active(
                true, false, false, DATE, ClockSecondsConfig.MARK_SLOT_NONE));
        assertTrue(StackedDateWidthGate.active(
                true, false, true, ClockSecondsConfig.MARK_SLOT_NONE, DATE));
    }

    @Test
    public void inactive_whenMarkOff() {
        assertFalse(StackedDateWidthGate.active(
                false, false, true, DATE, ClockSecondsConfig.MARK_SLOT_NONE));
    }

    @Test
    public void inactive_whenSecondsHidden() {
        assertFalse(StackedDateWidthGate.active(
                true, true, false, DATE, ClockSecondsConfig.MARK_SLOT_NONE));
    }

    @Test
    public void active_whenHideEnabledButSecondsOn() {
        assertTrue(StackedDateWidthGate.active(
                true, true, true, DATE, ClockSecondsConfig.MARK_SLOT_NONE));
    }

    @Test
    public void inactive_withoutDateSlot() {
        assertFalse(StackedDateWidthGate.active(
                true, false, true, WEEKDAY, ClockSecondsConfig.MARK_SLOT_NONE));
    }
}

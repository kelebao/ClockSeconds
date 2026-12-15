package io.github.kelebao.colorosclockseconds.hook;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class LunarMarkTextTest {
    @Test
    public void formatsRegularLunarDates() {
        assertEquals("腊月廿六", LunarMarkText.format(12, 26, false));
        assertEquals("正月初一", LunarMarkText.format(1, 1, false));
        assertEquals("冬月十五", LunarMarkText.format(11, 15, false));
        assertEquals("冬月二十", LunarMarkText.format(11, 20, false));
        assertEquals("腊月三十", LunarMarkText.format(12, 30, false));
    }

    @Test
    public void formatsLeapMonthAndRejectsInvalidInput() {
        assertEquals("闰六月廿三", LunarMarkText.format(6, 23, true));
        assertEquals("", LunarMarkText.format(0, 1, false));
        assertEquals("", LunarMarkText.format(13, 1, false));
        assertEquals("", LunarMarkText.format(1, 31, false));
    }
}

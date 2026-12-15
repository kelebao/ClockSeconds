package io.github.kelebao.colorosclockseconds;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** vc806: shared lunar labels must keep the existing display variants. */
public class LunarTextTest {
    @Test
    public void monthVariantsStayDistinct() {
        assertEquals("冬月", LunarText.monthFull(11));
        assertEquals("腊月", LunarText.monthFull(12));
        assertEquals("冬", LunarText.monthShort(11));
        assertEquals("腊", LunarText.monthShort(12));
        assertEquals("十一", LunarText.monthWeather(11));
        assertEquals("十二", LunarText.monthWeather(12));
        assertEquals("正月", LunarText.monthFull(1));
        assertEquals("正", LunarText.monthWeather(1));
    }

    @Test
    public void daysAndBounds() {
        assertEquals("初一", LunarText.day(1));
        assertEquals("初十", LunarText.day(10));
        assertEquals("二十", LunarText.day(20));
        assertEquals("廿三", LunarText.day(23));
        assertEquals("三十", LunarText.day(30));
        assertEquals("", LunarText.day(0));
        assertEquals("", LunarText.day(31));
        assertEquals("", LunarText.monthFull(0));
        assertEquals("", LunarText.monthWeather(13));
    }
}

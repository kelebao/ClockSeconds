package io.github.kelebao.colorosclockseconds.widget;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

/** vc483：节假日判定的纯函数单测。 */
public class HolidayCalendarTest {

    @Test
    public void fixed_knownDays() {
        assertEquals("元旦", HolidayCalendar.fixed(1, 1));
        assertEquals("劳动节", HolidayCalendar.fixed(5, 1));
        assertEquals("国庆节", HolidayCalendar.fixed(10, 1));
        assertEquals("圣诞节", HolidayCalendar.fixed(12, 25));
        assertNull(HolidayCalendar.fixed(7, 3));
    }

    @Test
    public void lunar_knownFestivals() {
        assertEquals("春节", HolidayCalendar.lunar(1, 1, false));
        assertEquals("元宵节", HolidayCalendar.lunar(1, 15, false));
        assertEquals("端午节", HolidayCalendar.lunar(5, 5, false));
        assertEquals("中秋节", HolidayCalendar.lunar(8, 15, false));
        assertNull(HolidayCalendar.lunar(4, 9, false));
        // 闰月不算节日
        assertNull(HolidayCalendar.lunar(5, 5, true));
    }

    @Test
    public void weekdayBased_nthWeekdayRules() {
        // 2026-11-26 是 11 月第 4 个星期四 → 感恩节
        assertEquals("感恩节", HolidayCalendar.weekdayBased(11, 26, HolidayCalendar.THU));
        // 2026-05-10 是 5 月第 2 个星期日 → 母亲节
        assertEquals("母亲节", HolidayCalendar.weekdayBased(5, 10, HolidayCalendar.SUN));
        // 2026-06-21 是 6 月第 3 个星期日 → 父亲节
        assertEquals("父亲节", HolidayCalendar.weekdayBased(6, 21, HolidayCalendar.SUN));
        // 同样是星期四但不在第 4 周，不算
        assertNull(HolidayCalendar.weekdayBased(11, 19, HolidayCalendar.THU));
    }

    @Test
    public void of_priorityLunarOverFixed() {
        // 2026-09-25 是中秋（农历八月十五），正好不是公历节日；这里构造 10-01 撞中秋的情形验证优先级
        assertEquals("中秋节", HolidayCalendar.of(10, 1, HolidayCalendar.THU, 8, 15, false));
        // 没有农历节日时，按星期优先于公历固定
        assertEquals("感恩节", HolidayCalendar.of(11, 26, HolidayCalendar.THU, 10, 18, false));
        // 只剩公历节日
        assertEquals("国庆节", HolidayCalendar.of(10, 1, HolidayCalendar.THU, 8, 11, false));
        assertNull(HolidayCalendar.of(7, 3, HolidayCalendar.FRI, 5, 19, false));
    }

    @Test
    public void tomorrowText_fallsBackToLunarDate() {
        // 无节日 → 农历日期文本
        assertEquals("农历十月十八", "农历" + HolidayCalendar.tomorrowText(7, 3, HolidayCalendar.FRI, 10, 18, false));
        // 有节日 → 节日名
        assertEquals("感恩节", HolidayCalendar.tomorrowText(11, 26, HolidayCalendar.THU, 10, 18, false));
    }

    @Test
    public void lunarDateText_handlesLeapAndBounds() {
        assertEquals("闰四月廿九", HolidayCalendar.lunarDateText(4, 29, true));
        assertEquals("", HolidayCalendar.lunarDateText(13, 1, false));
        assertEquals("", HolidayCalendar.lunarDateText(1, 31, false));
    }
}
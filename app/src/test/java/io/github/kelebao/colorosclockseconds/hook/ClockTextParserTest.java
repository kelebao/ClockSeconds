package io.github.kelebao.colorosclockseconds.hook;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** 时钟文本解析器的夹具测试：覆盖 ColorOS / HyperOS / MIUI / OriginOS / AOSP 常见文本。 */
public class ClockTextParserTest {

    @Test
    public void acceptsPlainClock() {
        ClockTextParser.Parsed p = ClockTextParser.parse("12:34");
        assertNotNull(p);
        assertEquals(12, p.hour);
        assertEquals(34, p.minute);
        assertFalse(p.hasSeconds);
        assertFalse(p.hasDate);
        assertEquals("12:34", p.timePrefix);
    }

    @Test
    public void acceptsSecondsAndZeroWidthMark() {
        ClockTextParser.Parsed p = ClockTextParser.parse("12:34:56\u200B");
        assertNotNull(p);
        assertTrue(p.hasSeconds);
        assertEquals(56, p.second);
        assertEquals("12:34", p.timePrefix);
    }

    @Test
    public void acceptsPeriodPrefix() {
        ClockTextParser.Parsed p = ClockTextParser.parse("上午 9:05");
        assertNotNull(p);
        assertEquals("上午", p.period);
        assertEquals(9, p.hour);
        assertEquals(5, p.minute);
        assertEquals("上午 9:05", p.timePrefix);
    }

    @Test
    public void acceptsFullWidthColon() {
        ClockTextParser.Parsed p = ClockTextParser.parse("12：34");
        assertNotNull(p);
        assertEquals(12, p.hour);
        assertEquals(34, p.minute);
    }

    @Test
    public void acceptsCalendarDateSuffix() {
        ClockTextParser.Parsed p = ClockTextParser.parse("18:33 11月20日 周五");
        assertNotNull(p);
        assertTrue(p.hasDate);
        assertEquals("11月20日 周五", p.suffix);
        assertEquals(18, p.hour);
        assertEquals(33, p.minute);
    }

    @Test
    public void acceptsLongCalendarDateSuffix() {
        ClockTextParser.Parsed p = ClockTextParser.parse("18:33 2026年11月20日 星期五");
        assertNotNull(p);
        assertTrue(p.hasDate);
        assertEquals("2026年11月20日 星期五", p.suffix);
    }

    @Test
    public void acceptsNumericDateSuffix() {
        ClockTextParser.Parsed p = ClockTextParser.parse("18:33 11/20 周五");
        assertNotNull(p);
        assertTrue(p.hasDate);
        assertEquals("11/20 周五", p.suffix);
    }

    @Test
    public void acceptsWeekdayOnlySuffix() {
        ClockTextParser.Parsed p = ClockTextParser.parse("12:34 周六");
        assertNotNull(p);
        assertTrue(p.hasDate);
        assertEquals("周六", p.suffix);
    }

    @Test
    public void rejectsEmptyAndPlaceholder() {
        assertNull(ClockTextParser.parse(""));
        assertNull(ClockTextParser.parse("   "));
        assertNull(ClockTextParser.parse(":48"));
        assertNull(ClockTextParser.parse("\u200B"));
    }

    @Test
    public void rejectsBusinessText() {
        assertNull(ClockTextParser.parse("预计13:01送达"));
        assertNull(ClockTextParser.parse("13:01 会议"));
        assertNull(ClockTextParser.parse("订单 13:01"));
    }

    @Test
    public void rejectsPureDate() {
        assertNull(ClockTextParser.parse("11月20日 周五"));
        assertNull(ClockTextParser.parse("周五"));
        assertNull(ClockTextParser.parse("2026-11-20"));
    }

    @Test
    public void rejectsOutOfRange() {
        assertNull(ClockTextParser.parse("24:00"));
        assertNull(ClockTextParser.parse("12:60"));
        assertNull(ClockTextParser.parse("12:34:99"));
        assertNull(ClockTextParser.parse("12:34 周八"));
    }

    @Test
    public void describeIsStable() {
        assertEquals("09:05", ClockTextParser.describe("上午 9:05"));
        assertEquals("12:34:56", ClockTextParser.describe("12:34:56"));
        assertEquals("none", ClockTextParser.describe("预计13:01送达"));
    }

    @Test
    public void leadingDateBeforeTime() {
        ClockTextParser.Parsed p = ClockTextParser.parse("2026/12/5 18:01");
        assertNotNull(p);
        assertEquals(18, p.hour);
        assertEquals(1, p.minute);
        assertEquals("18:01", p.timePrefix);
        assertEquals("", p.suffix);
        assertEquals("2026/12/5 18:01", p.original);
    }

    @Test
    public void leadingDateWithWeekdaySuffix() {
        ClockTextParser.Parsed p = ClockTextParser.parse("2026/12/5 18:01 周六");
        assertNotNull(p);
        assertEquals("18:01", p.timePrefix);
        assertEquals("周六", p.suffix);
    }
}

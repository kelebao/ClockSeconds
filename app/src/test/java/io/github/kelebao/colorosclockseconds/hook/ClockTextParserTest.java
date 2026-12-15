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
    }

    @Test
    public void leadingDateWithWeekdaySuffix() {
        ClockTextParser.Parsed p = ClockTextParser.parse("2026/12/5 18:01 周六");
        assertNotNull(p);
        assertEquals("18:01", p.timePrefix);
        assertEquals("周六", p.suffix);
    }

    @Test
    public void leadingDatePartIsAvailableForRebuild() {
        assertEquals("2026/12/5", ClockTextParser.leadingDatePart("2026/12/5 18:01 周六"));
        assertEquals("12月15日", ClockTextParser.leadingDatePart("12月15日 18:01"));
        assertEquals("", ClockTextParser.leadingDatePart("18:01 周六"));
    }

    @Test
    public void acceptsTrailingAmPm() {
        ClockTextParser.Parsed p = ClockTextParser.parse("3:43 PM");
        assertNotNull(p);
        assertEquals(3, p.hour);
        assertEquals(43, p.minute);
        assertEquals("PM", p.period);
        assertEquals("3:43 PM", p.timePrefix);
        assertEquals("", p.suffix);
    }

    @Test
    public void acceptsTrailingAmPmWithSecondsAndNbsp() {
        ClockTextParser.Parsed p = ClockTextParser.parse("3:43:20\u00A0PM");
        assertNotNull(p);
        assertTrue(p.hasSeconds);
        assertEquals(20, p.second);
        assertEquals("PM", p.period);
        ClockTextParser.Parsed q = ClockTextParser.parse("下午\u202F3:43");
        assertNotNull(q);
        assertEquals("下午", q.period);
    }

    @Test
    public void acceptsTrailingAmPmBeforeWeekdaySuffix() {
        ClockTextParser.Parsed p = ClockTextParser.parse("3:43 PM 周六");
        assertNotNull(p);
        assertEquals("PM", p.period);
        assertEquals("周六", p.suffix);
        assertTrue(p.hasDate);
    }

    @Test
    public void parseWithFallback_handlesModuleRenderedDatePlaceholder() {
        // vc791 H6: 日期模式写出来的是 "0 15:43:20​"；整串解析失败，必须回退 BASE_TEXT。
        assertNull(ClockTextParser.parse("0 15:43:20​"));
        ClockTextParser.Parsed p = ClockTextParser.parseWithFallback(
                "0 15:43:20​", "15:43");
        assertNotNull(p);
        assertEquals(15, p.hour);
        assertEquals(43, p.minute);
        // 日期后缀模式同理："15:43:20 0"。
        assertNull(ClockTextParser.parse("15:43:20 0​"));
        assertNotNull(ClockTextParser.parseWithFallback("15:43:20 0​", "15:43"));
        // 回退也失败时仍然是 null。
        assertNull(ClockTextParser.parseWithFallback("0 15:43:20​", "会议 13:01"));
    }
}

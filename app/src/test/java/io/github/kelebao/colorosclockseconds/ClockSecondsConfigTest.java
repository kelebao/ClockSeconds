package io.github.kelebao.colorosclockseconds;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * 纯函数单元测试（不依赖 Android 运行时，可在 JVM 直接跑）。
 * 覆盖手势归一化、秒数补零后缀、小时十位检测。
 */
public class ClockSecondsConfigTest {

    @Test
    public void normalizeGesture_doubleTap_stays() {
        assertEquals(ClockSecondsConfig.GESTURE_DOUBLE_TAP,
                ClockSecondsConfig.normalizeGesture(ClockSecondsConfig.GESTURE_DOUBLE_TAP));
    }

    @Test
    public void normalizeGesture_legacyLongPress_becomesClick() {
        // 旧版「长按切换」(1) 必须归一为单击 (0)。
        assertEquals(ClockSecondsConfig.GESTURE_CLICK,
                ClockSecondsConfig.normalizeGesture(ClockSecondsConfig.GESTURE_LONG_PRESS_LEGACY));
    }

    @Test
    public void normalizeGesture_invalid_becomesClick() {
        assertEquals(ClockSecondsConfig.GESTURE_CLICK,
                ClockSecondsConfig.normalizeGesture(999));
        assertEquals(ClockSecondsConfig.GESTURE_CLICK,
                ClockSecondsConfig.normalizeGesture(-1));
    }

    @Test
    public void secondsSuffix_padsZero() {
        assertEquals(":00", ClockSecondsConfig.secondsSuffix(0));
        assertEquals(":07", ClockSecondsConfig.secondsSuffix(7));
        assertEquals(":59", ClockSecondsConfig.secondsSuffix(59));
    }

    @Test
    public void secondsSuffix_outOfRange_clamped() {
        assertEquals(":00", ClockSecondsConfig.secondsSuffix(-5));
        assertEquals(":00", ClockSecondsConfig.secondsSuffix(120));
    }

    @Test
    public void hasTwoDigitHour_detects() {
        assertTrue(ClockSecondsConfig.hasTwoDigitHour("13:45"));
        assertTrue(ClockSecondsConfig.hasTwoDigitHour("05:09:30"));
        // 单位数小时（无前导零）不是「两位数字开头」。
        assertFalse(ClockSecondsConfig.hasTwoDigitHour("9:45"));
        assertFalse(ClockSecondsConfig.hasTwoDigitHour(""));
        assertFalse(ClockSecondsConfig.hasTwoDigitHour(null));
        // 开头是字母 / 非数字，不算。
        assertFalse(ClockSecondsConfig.hasTwoDigitHour("AM9:45"));
    }

    @Test
    public void slotOfChar_mapsEachDigitInHhMmSs() {
        String t = "23:41:52";
        // 时十 / 时个 / 分十 / 分个 / 秒十 / 秒个
        assertEquals(0, ClockSecondsConfig.slotOfChar(t, 0));
        assertEquals(1, ClockSecondsConfig.slotOfChar(t, 1));
        assertEquals(2, ClockSecondsConfig.slotOfChar(t, 3));
        assertEquals(3, ClockSecondsConfig.slotOfChar(t, 4));
        assertEquals(4, ClockSecondsConfig.slotOfChar(t, 6));
        assertEquals(5, ClockSecondsConfig.slotOfChar(t, 7));
    }

    @Test
    public void slotOfChar_ignoresSeparatorsAndTrailingZeroWidth() {
        String t = "23:41:52\u200B";
        // 冒号不是数字位。
        assertEquals(-1, ClockSecondsConfig.slotOfChar(t, 2));
        // 结尾零宽空格不影响秒个位判定。
        assertEquals(5, ClockSecondsConfig.slotOfChar(t, 7));
        assertEquals(-1, ClockSecondsConfig.slotOfChar(t, t.length() - 1));
        // 越界/空/null。
        assertEquals(-1, ClockSecondsConfig.slotOfChar(t, -1));
        assertEquals(-1, ClockSecondsConfig.slotOfChar(t, 99));
        assertEquals(-1, ClockSecondsConfig.slotOfChar(null, 0));
    }

    @Test
    public void slotOfChar_singleDigitHour_isHourOnes() {
        // 单位数小时（无前导零）：那一位是「时个位」(1)，不是「时十位」(0)。
        assertEquals(1, ClockSecondsConfig.slotOfChar("9:41", 0));
        assertEquals(2, ClockSecondsConfig.slotOfChar("9:41", 2));
        assertEquals(3, ClockSecondsConfig.slotOfChar("9:41", 3));
    }

    @Test
    public void slotOfChar_hourMinuteOnly_hasNoSecondSlots() {
        assertEquals(0, ClockSecondsConfig.slotOfChar("23:41", 0));
        assertEquals(3, ClockSecondsConfig.slotOfChar("23:41", 4));
        // 只有两个字段时，不存在秒位。
        assertEquals(-1, ClockSecondsConfig.slotOfChar("23:41", 5));
    }

    @Test
    public void slotOfChar_fullClock_mapsAllSixDigits() {
        String s = "17:39:45";
        assertEquals(0, ClockSecondsConfig.slotOfChar(s, 0));
        assertEquals(1, ClockSecondsConfig.slotOfChar(s, 1));
        assertEquals(2, ClockSecondsConfig.slotOfChar(s, 3));
        assertEquals(3, ClockSecondsConfig.slotOfChar(s, 4));
        assertEquals(4, ClockSecondsConfig.slotOfChar(s, 6));
        assertEquals(5, ClockSecondsConfig.slotOfChar(s, 7));
    }

    @Test
    public void slotOfChar_singleDigitHour_isOnesSlot() {
        // 9:41 无前导零：'9' 属「时个位」(1)，'4'→2，'1'→3。
        String s = "9:41";
        assertEquals(1, ClockSecondsConfig.slotOfChar(s, 0));
        assertEquals(2, ClockSecondsConfig.slotOfChar(s, 2));
        assertEquals(3, ClockSecondsConfig.slotOfChar(s, 3));
    }

    @Test
    public void slotOfChar_nonDigitsAndRange_returnMinusOne() {
        String s = "17:39:45\u200B";
        assertEquals(-1, ClockSecondsConfig.slotOfChar(s, 2));   // 冒号
        assertEquals(-1, ClockSecondsConfig.slotOfChar(s, 8));   // 结尾零宽空格
        assertEquals(-1, ClockSecondsConfig.slotOfChar(s, 99));  // 越界
        assertEquals(-1, ClockSecondsConfig.slotOfChar(null, 0));
        assertEquals(-1, ClockSecondsConfig.slotOfChar("12:00", -1));
    }

    @Test
    public void delayToNextSecond_alignsToSamePhase() {
        // 任何相位都落到「下一整秒 + 20ms」，保证浮窗 / 状态栏 / 预览同一秒翻转。
        assertEquals(1020L, ClockSecondsConfig.delayToNextSecond(1000L));
        assertEquals(40L, ClockSecondsConfig.delayToNextSecond(1980L));
        assertEquals(21L, ClockSecondsConfig.delayToNextSecond(1999L));
        assertEquals(520L, ClockSecondsConfig.delayToNextSecond(1500L));
    }
}

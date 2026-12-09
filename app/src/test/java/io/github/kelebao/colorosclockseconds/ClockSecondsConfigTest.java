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
    public void markLayout_defaultFillsFixedSlot() {
        // vc558：日期填充被用户否决（挤占状态栏图标空间），默认回到经典空格样式。
        assertEquals(ClockSecondsConfig.MARK_LAYOUT_CLASSIC,
                ClockSecondsConfig.getMarkLayout(null));
    }

    @Test
    public void markDefaults_afterAndClockSize() {
        // vc596 起默认字号 = 状态栏时间字号（滑块停在 100%）；位置仍是「时间后面」。
        assertEquals(ClockSecondsConfig.MARK_POSITION_AFTER,
                ClockSecondsConfig.getMarkPosition(null));
        assertEquals(ClockSecondsConfig.MARK_SIZE_PERCENT_DEFAULT,
                ClockSecondsConfig.getMarkSizePercent(null));
        assertEquals(ClockSecondsConfig.MARK_MODE_PERIOD,
                ClockSecondsConfig.getMarkMode(null));
    }

    @Test
    public void markSizePercent_legacyValuesMigrate() {
        // vc596 之前存的是 0=正常 / 1=较小，升级后要落到 100% / 62%，观感不变
        assertEquals(100, ClockSecondsConfig.markSizePercentFromStored(0));
        assertEquals(62, ClockSecondsConfig.markSizePercentFromStored(1));
    }

    @Test
    public void markSizePercent_clampedToSliderRange() {
        assertEquals(40, ClockSecondsConfig.markSizePercentFromStored(-30));
        assertEquals(140, ClockSecondsConfig.markSizePercentFromStored(999));
        assertEquals(85, ClockSecondsConfig.markSizePercentFromStored(85));
        assertEquals(40, ClockSecondsConfig.clampMarkSizePercent(1));
        assertEquals(140, ClockSecondsConfig.clampMarkSizePercent(200));
        assertEquals(120, ClockSecondsConfig.clampMarkSizePercent(120));
        assertEquals(100, ClockSecondsConfig.MARK_SIZE_PERCENT_DEFAULT);
    }

    @Test
    public void markColor_defaultOff() {
        assertFalse(ClockSecondsConfig.isMarkColorEnabled(null));
    }

    @Test
    public void formatMarkDate_numericSlashNoPadding() {
        java.util.Calendar cal = java.util.Calendar.getInstance();
        cal.clear();
        cal.set(2025, java.util.Calendar.DECEMBER, 5);
        assertEquals("2025/12/5", ClockSecondsConfig.formatMarkDate(cal.getTime()));
        cal.set(2026, java.util.Calendar.JANUARY, 9);
        assertEquals("2026/1/9", ClockSecondsConfig.formatMarkDate(cal.getTime()));
    }

    @Test
    public void normalizeMarkCustomText_trimsAndStripsZeroWidth() {
        assertEquals("周一 快乐",
                ClockSecondsConfig.normalizeMarkCustomText(
                        "  ​周一​ 快乐﻿  "));
        assertEquals("", ClockSecondsConfig.normalizeMarkCustomText(null));
        assertEquals("", ClockSecondsConfig.normalizeMarkCustomText("   "));
    }

    @Test
    public void normalizeMarkCustomText_replacesNewlinesAndTruncates() {
        String mixed = "a" + (char) 10 + "b" + (char) 13 + "c";
        assertEquals("a b c", ClockSecondsConfig.normalizeMarkCustomText(mixed));
        StringBuilder longText = new StringBuilder();
        for (int i = 0; i < ClockSecondsConfig.MARK_CUSTOM_MAX + 8; i++) {
            longText.append('x');
        }
        assertEquals(ClockSecondsConfig.MARK_CUSTOM_MAX,
                ClockSecondsConfig.normalizeMarkCustomText(longText.toString()).length());
    }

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

    // ---- vc480：按指定背景色的 WCAG 对比度校正（天气组件卡片） ----

    /** 天气卡片渐变中位色 #3B2A91。 */
    private static final int CARD_PURPLE = 0xFF3B2A91;

    /** 独立复算对比度，避免与被测代码共用实现而自证。 */
    private static float contrastRatio(int a, int b) {
        float la = ClockSecondsConfig.relativeLuminance(a);
        float lb = ClockSecondsConfig.relativeLuminance(b);
        return (Math.max(la, lb) + 0.05f) / (Math.min(la, lb) + 0.05f);
    }

    @Test
    public void adaptColorAgainst_pureBlueOnPurpleCard_onlyLiftsToTarget() {
        // 纯蓝在紫卡片上原本对比度不足，需要提亮；但只该提到刚好达标。
        int out = ClockSecondsConfig.adaptColorAgainst(0xFF0000FF, CARD_PURPLE, 3.0f);
        assertEquals(0xFF8282FF, out);
        // 回归护栏：旧的一刀切（推到亮度 0.75）会得到 #B7B7FF，明显发白，不许回来。
        assertTrue("不得回退到旧的发白色 #B7B7FF", out != 0xFFB7B7FF);
        float ratio = contrastRatio(out, CARD_PURPLE);
        assertTrue("对比度须达标 3:1，实测 " + ratio, ratio >= 3.0f);
        assertTrue("不得过度提亮（上限 4:1），实测 " + ratio, ratio < 4.0f);
    }

    @Test
    public void adaptColorAgainst_alreadyReadableColors_untouched() {
        // 黄绿起点亮度本就够（8.47:1），必须原样保留——这正是「只有右端蓝色变浅」的成因。
        assertEquals(0xFFB0F832, ClockSecondsConfig.adaptColorAgainst(0xFFB0F832, CARD_PURPLE, 3.0f));
        assertEquals(0xFFFFFFFF, ClockSecondsConfig.adaptColorAgainst(0xFFFFFFFF, CARD_PURPLE, 3.0f));
    }

    @Test
    public void adaptColorAgainst_preservesAlpha() {
        int out = ClockSecondsConfig.adaptColorAgainst(0x800000FF, CARD_PURPLE, 3.0f);
        assertEquals(0x80, (out >>> 24) & 0xFF);
    }

    @Test
    public void adaptColorAgainst_lightBackground_darkensInstead() {
        // 浅底（白）上亮黄不足以看清，应往下压而不是提亮。
        int out = ClockSecondsConfig.adaptColorAgainst(0xFFFFFF00, 0xFFFFFFFF, 4.5f);
        assertTrue("浅底应压暗", ClockSecondsConfig.relativeLuminance(out)
                < ClockSecondsConfig.relativeLuminance(0xFFFFFF00));
        assertTrue("对比度须达标 4.5:1，实测 " + contrastRatio(out, 0xFFFFFFFF),
                contrastRatio(out, 0xFFFFFFFF) >= 4.5f);
    }

    @Test
    public void adaptColorForBackground_blackAndWhiteStaysEquivalent() {
        // 状态栏路径：深底行为与旧的纯黑近似保持一致（不达标就提亮）。
        int out = ClockSecondsConfig.adaptColorForBackground(0xFF0000FF, 0xFFFFFFFF);
        assertTrue(contrastRatio(out, 0xFF000000) >= 3.0f);
    }
}

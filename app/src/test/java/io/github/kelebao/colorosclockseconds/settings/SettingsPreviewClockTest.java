package io.github.kelebao.colorosclockseconds.settings;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class SettingsPreviewClockTest {
    @Test
    public void skeletonFollows12And24HourSetting() {
        assertEquals("Hms", SettingsPreviewClock.previewPatternSkeleton(true, true));
        assertEquals("Hm", SettingsPreviewClock.previewPatternSkeleton(true, false));
        assertEquals("hms", SettingsPreviewClock.previewPatternSkeleton(false, true));
        assertEquals("hm", SettingsPreviewClock.previewPatternSkeleton(false, false));
    }

    @Test
    public void stripDayPeriodPattern_removesImplicitAmPm() {
        assertEquals("h:mm:ss", SettingsPreviewClock.stripDayPeriodPattern("h:mm:ss a"));
        assertEquals("h:mm:ss", SettingsPreviewClock.stripDayPeriodPattern("ah:mm:ss"));
        assertEquals("H:mm:ss", SettingsPreviewClock.stripDayPeriodPattern("H:mm:ss"));
    }
}

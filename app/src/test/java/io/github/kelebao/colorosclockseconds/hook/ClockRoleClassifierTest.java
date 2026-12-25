package io.github.kelebao.colorosclockseconds.hook;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** 角色分类器夹具测试：窗口类型优先，资源名/类名只做兜底加分。 */
public class ClockRoleClassifierTest {

    private static ClockViewFacts.Builder live(String res, String cls, String text) {
        return ClockViewFacts.builder()
                .resourceName(res)
                .className(cls)
                .text(text)
                .attached(true)
                .shown(true)
                .laidOut(true)
                .width(160)
                .height(40)
                .alpha(255)
                .left(40)
                .top(10)
                .right(200)
                .bottom(50)
                .textSizeSp(14f)
                .density(2.75f);
    }

    private static ClockTextParser.Parsed parse(String text) {
        ClockTextParser.Parsed p = ClockTextParser.parse(text);
        if (p == null) {
            throw new AssertionError("not a clock text: " + text);
        }
        return p;
    }

    @Test
    public void statusBarWindowWins() {
        ClockViewFacts f = live("clock", "com.android.systemui.statusbar.policy.Clock", "12:34")
                .windowType(2000)
                .statusBarWindow(true)
                .hasStatusBarName(true)
                .hasClockName(true)
                .build();
        ClockRoleClassifier.Result r = ClockRoleClassifier.classify(f, parse("12:34"), false);
        assertEquals(ClockRoleClassifier.Role.STATUS_BAR, r.role);
        assertTrue(r.writable);
        assertEquals(100, r.score);
    }

    @Test
    public void largeScreenDateClockGetsDateRole() {
        ClockViewFacts f = live("time", "com.android.systemui.statusbar.views.MiuiDateTimeView",
                "18:33 11月20日 周五")
                .windowType(2000)
                .statusBarWindow(true)
                .largeScreen(true)
                .hasStatusBarName(true)
                .hasDateName(true)
                .build();
        ClockRoleClassifier.Result r = ClockRoleClassifier.classify(
                f, parse("18:33 11月20日 周五"), true);
        assertEquals(ClockRoleClassifier.Role.DATE, r.role);
        assertTrue(r.writable);
    }

    @Test
    public void phoneDoesNotTakeCalendarDateClock() {
        ClockViewFacts f = live("time", "com.android.systemui.statusbar.views.MiuiDateTimeView",
                "18:33 11月20日 周五")
                .windowType(2000)
                .statusBarWindow(true)
                .largeScreen(false)
                .hasStatusBarName(true)
                .hasDateName(true)
                .build();
        ClockRoleClassifier.Result r = ClockRoleClassifier.classify(
                f, parse("18:33 11月20日 周五"), false);
        assertEquals(ClockRoleClassifier.Role.NONE, r.role);
        assertFalse(r.writable);
        assertTrue(r.reasonText().contains("date-disabled"));
    }

    @Test
    public void phoneStillHandlesWeekdayOnlyClock() {
        ClockViewFacts f = live("clock", "com.android.systemui.statusbar.policy.Clock", "12:34 周六")
                .windowType(2000)
                .statusBarWindow(true)
                .largeScreen(false)
                .hasStatusBarName(true)
                .hasClockName(true)
                .build();
        ClockRoleClassifier.Result r = ClockRoleClassifier.classify(f, parse("12:34 周六"), false);
        assertEquals(ClockRoleClassifier.Role.STATUS_BAR, r.role);
        assertTrue(r.writable);
    }

    @Test
    public void phoneStillHandlesSundayLabel() {
        ClockViewFacts f = live("clock", "com.android.systemui.statusbar.policy.Clock", "12:34 周日")
                .windowType(2000)
                .statusBarWindow(true)
                .largeScreen(false)
                .hasStatusBarName(true)
                .hasClockName(true)
                .build();
        ClockRoleClassifier.Result r = ClockRoleClassifier.classify(f, parse("12:34 周日"), false);
        assertEquals(ClockRoleClassifier.Role.STATUS_BAR, r.role);
        assertTrue(r.writable);
    }

    @Test
    public void notificationHeaderInsideRowIsStillRecognised() {
        ClockViewFacts f = live("header_clock",
                "com.android.systemui.statusbar.views.MiuiNotificationHeaderClock", "12:34:56")
                .windowType(2040)
                .shadeWindow(true)
                .insideNotificationRow(true)
                .parentChain("com.android.systemui.statusbar.notificationheader.NotificationHeaderView")
                .hasQsName(true)
                .build();
        ClockRoleClassifier.Result r = ClockRoleClassifier.classify(f, parse("12:34:56"), false);
        assertEquals(ClockRoleClassifier.Role.NOTIFICATION_HEADER, r.role);
        assertTrue(r.writable);
    }

    @Test
    public void shadeQsClock() {
        ClockViewFacts f = live("qs_footer_clock", "com.oplus.systemui.qs.widget.SimpleQsClock",
                "12:34:56")
                .windowType(2040)
                .shadeWindow(true)
                .hasQsName(true)
                .build();
        ClockRoleClassifier.Result r = ClockRoleClassifier.classify(f, parse("12:34:56"), false);
        assertEquals(ClockRoleClassifier.Role.QS, r.role);
        assertTrue(r.writable);
    }

    @Test
    public void notificationHeaderClock() {
        ClockViewFacts f = live("header_clock",
                "com.android.systemui.statusbar.views.MiuiNotificationHeaderClock", "12:34:56")
                .windowType(2040)
                .shadeWindow(true)
                .parentChain("com.android.systemui.statusbar.notificationheader.NotificationHeaderView")
                .hasQsName(true)
                .build();
        ClockRoleClassifier.Result r = ClockRoleClassifier.classify(f, parse("12:34:56"), false);
        assertEquals(ClockRoleClassifier.Role.NOTIFICATION_HEADER, r.role);
        assertTrue(r.writable);
    }

    @Test
    public void keyguardAndAodAreRejected() {
        ClockViewFacts keyguard = live("clock", "com.android.systemui.statusbar.policy.Clock", "12:34")
                .windowType(2004)
                .keyguardWindow(true)
                .insideKeyguard(true)
                .hasStatusBarName(true)
                .build();
        assertEquals(ClockRoleClassifier.Role.NONE,
                ClockRoleClassifier.classify(keyguard, parse("12:34"), false).role);

        ClockViewFacts aod = live("clock", "com.android.systemui.statusbar.policy.Clock", "12:34")
                .windowType(2023)
                .aodWindow(true)
                .hasStatusBarName(true)
                .build();
        assertEquals(ClockRoleClassifier.Role.NONE,
                ClockRoleClassifier.classify(aod, parse("12:34"), false).role);
    }

    @Test
    public void notificationRowIsRejected() {
        ClockViewFacts f = live("time", "android.widget.TextView", "12:34")
                .windowType(2040)
                .shadeWindow(true)
                .insideNotificationRow(true)
                .build();
        assertEquals(ClockRoleClassifier.Role.NONE,
                ClockRoleClassifier.classify(f, parse("12:34"), false).role);
    }

    @Test
    public void notLiveIsNotWritable() {
        ClockViewFacts f = live("clock", "com.android.systemui.statusbar.policy.Clock", "12:34")
                .windowType(2000)
                .statusBarWindow(true)
                .shown(false)
                .hasStatusBarName(true)
                .hasClockName(true)
                .build();
        ClockRoleClassifier.Result r = ClockRoleClassifier.classify(f, parse("12:34"), false);
        assertEquals(ClockRoleClassifier.Role.STATUS_BAR, r.role);
        assertFalse(r.writable);
    }

    @Test
    public void nullParsedIsRejected() {
        ClockViewFacts f = live("clock", "com.android.systemui.statusbar.policy.Clock", ":48")
                .windowType(2000)
                .statusBarWindow(true)
                .hasStatusBarName(true)
                .build();
        ClockRoleClassifier.Result r = ClockRoleClassifier.classify(f, null, false);
        assertEquals(ClockRoleClassifier.Role.NONE, r.role);
        assertFalse(r.writable);
        assertTrue(r.reasonText().contains("no-time-text"));
    }

    @Test
    public void nameFallbacks() {
        ClockViewFacts bar = live("clock", "android.widget.TextView", "12:34")
                .hasStatusBarName(true)
                .build();
        assertEquals(ClockRoleClassifier.Role.STATUS_BAR,
                ClockRoleClassifier.classify(bar, parse("12:34"), false).role);

        ClockViewFacts qs = live("big_time", "android.widget.TextView", "12:34:56")
                .hasQsName(true)
                .build();
        assertEquals(ClockRoleClassifier.Role.QS,
                ClockRoleClassifier.classify(qs, parse("12:34:56"), false).role);

        ClockViewFacts date = live("time", "android.widget.TextView", "18:33 11月20日 周五")
                .hasDateName(true)
                .largeScreen(true)
                .build();
        assertEquals(ClockRoleClassifier.Role.DATE,
                ClockRoleClassifier.classify(date, parse("18:33 11月20日 周五"), true).role);

        ClockViewFacts clock = live("my_clock", "android.widget.TextView", "12:34")
                .hasClockName(true)
                .top(10)
                .build();
        assertEquals(ClockRoleClassifier.Role.STATUS_BAR,
                ClockRoleClassifier.classify(clock, parse("12:34"), false).role);
    }

    @Test
    public void unknownIsNone() {
        ClockViewFacts f = live("label", "android.widget.TextView", "12:34").build();
        ClockRoleClassifier.Result r = ClockRoleClassifier.classify(f, parse("12:34"), false);
        assertEquals(ClockRoleClassifier.Role.NONE, r.role);
        assertFalse(r.writable);
    }

    @Test
    public void mediaProgressTimeIsNeverAClock() {
        ClockViewFacts f = live("media_progress_time", "android.widget.TextView", "02:30")
                .windowType(2030)
                .shadeWindow(true)
                .insideShade(true)
                .textSizeSp(22f)
                .hasQsName(true)
                .parentChain("com.android.systemui.media.MediaControlView media_session seekbar progress")
                .build();
        ClockRoleClassifier.Result r = ClockRoleClassifier.classify(f, parse("02:30"), false);
        assertEquals(ClockRoleClassifier.Role.NONE, r.role);
        assertFalse(r.writable);
        assertTrue(r.reasons.contains("media-control"));
    }
}

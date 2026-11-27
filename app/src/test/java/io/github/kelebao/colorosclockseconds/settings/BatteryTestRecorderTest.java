
package io.github.kelebao.colorosclockseconds.settings;

import static org.junit.Assert.*;

import org.junit.Test;

import java.util.Map;

public class BatteryTestRecorderTest {
    @Test public void clampMinutesFallsBackForInvalidInput() {
        assertEquals(30L, BatteryTestRecorder.clampMinutes("", 30L));
        assertEquals(30L, BatteryTestRecorder.clampMinutes("abc", 30L));
        assertEquals(30L, BatteryTestRecorder.clampMinutes("4", 30L));
        assertEquals(30L, BatteryTestRecorder.clampMinutes("241", 30L));
        assertEquals(45L, BatteryTestRecorder.clampMinutes("45", 30L));
    }

    @Test public void defaultMinutesMatchModes() {
        assertEquals(30L, BatteryTestRecorder.defaultMinutes("idle"));
        assertEquals(120L, BatteryTestRecorder.defaultMinutes("usage"));
    }

    @Test public void formatElapsedHandlesHours() {
        assertEquals("00:00:00", BatteryTestRecorder.formatElapsed(-1));
        assertEquals("00:01:30", BatteryTestRecorder.formatElapsed(90000));
        assertEquals("02:00:05", BatteryTestRecorder.formatElapsed(7205000));
    }

    @Test public void phaseHelpersAreStable() {
        assertEquals(BatteryTestRecorder.PHASE_PLAIN,
                BatteryTestRecorder.otherPhase(BatteryTestRecorder.PHASE_TINTED));
        assertEquals(BatteryTestRecorder.PHASE_TINTED,
                BatteryTestRecorder.otherPhase(BatteryTestRecorder.PHASE_PLAIN));
        assertEquals("上色段", BatteryTestRecorder.phaseLabel(BatteryTestRecorder.PHASE_TINTED));
        assertEquals("不上色段", BatteryTestRecorder.phaseLabel(BatteryTestRecorder.PHASE_PLAIN));
    }

    @Test public void usageGuideCyclesSixStableSteps() {
        assertEquals(0, BatteryTestRecorder.usageStepIndex(0));
        assertEquals(1, BatteryTestRecorder.usageStepIndex(10L * 60L * 1000L));
        assertEquals(0, BatteryTestRecorder.usageStepIndex(60L * 60L * 1000L));
        assertTrue(BatteryTestRecorder.usagePrompt(0).contains("通知栏"));
        assertTrue(BatteryTestRecorder.usagePrompt(1).contains("应用"));
        Map<String, String> entry = BatteryTestRecorder.guideEntry(2);
        assertEquals("2", entry.get("step"));
        assertEquals(BatteryTestRecorder.usagePrompt(2), entry.get("prompt"));
    }

    @Test public void headerAndSummaryContainRequiredFields() {
        String h = BatteryTestRecorder.header("s1", "idle", 30, "PHP110", "vc472");
        assertTrue(h.contains("history_policy"));
        assertTrue(h.contains("不清空"));
        assertTrue(h.contains("vc472"));
        String s = BatteryTestRecorder.summary(java.util.Collections.singletonMap("conclusion", "有效"));
        assertTrue(s.contains("会话摘要"));
        assertTrue(s.contains("conclusion=有效"));
    }

    @Test public void lineUsesEventAndDetail() {
        String l = BatteryTestRecorder.line("START", "mode=idle");
        assertTrue(l.contains("| START |"));
        assertTrue(l.contains("mode=idle"));
    }
}

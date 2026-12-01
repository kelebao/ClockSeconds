package io.github.kelebao.colorosclockseconds.widget;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class AnalogClockAnglesTest {
    @Test public void hourMinuteSecondAngles() {
        assertEquals(90f, AnalogClockAngles.hour(3, 0, 0), 0.001f);
        assertEquals(180f, AnalogClockAngles.minute(0, 30, 0), 0.001f);
        assertEquals(0f, AnalogClockAngles.second(0L), 0.001f);
    }

    @Test public void smoothHandAngles() {
        assertEquals(93f, AnalogClockAngles.hour(3, 6, 0), 0.001f);
        assertEquals(186f, AnalogClockAngles.minute(0, 31, 0), 0.001f);
        assertEquals(90f, AnalogClockAngles.second(15000L), 0.001f);
    }

    @Test public void secondWrapsEveryMinute() {
        assertEquals(354f, AnalogClockAngles.second(59000L), 0.001f);
        assertEquals(0f, AnalogClockAngles.second(60000L), 0.001f);
        assertEquals(6f, AnalogClockAngles.second(61000L), 0.001f);
    }

    @Test public void minuteScaleAlignsCurrentMinute() {
        assertEquals(0f, AnalogClockAngles.minuteScale(0L), 0.001f);
        assertEquals(3f, AnalogClockAngles.minuteScale(30000L), 0.001f);
        assertEquals(162f, AnalogClockAngles.minuteScale(27L * 60L * 1000L), 0.001f);
        assertEquals(165f, AnalogClockAngles.minuteScale(27L * 60L * 1000L + 30000L), 0.001f);
        assertEquals(0f, AnalogClockAngles.minuteScale(60L * 60L * 1000L), 0.001f);
    }

    @Test public void minuteScaleOneBasedAlignsCurrentMinuteLabel() {
        assertEquals(0f, AnalogClockAngles.minuteScaleOneBased(60_000L), 0.001f);
        assertEquals(222f, AnalogClockAngles.minuteScaleOneBased(38L * 60L * 1000L), 0.001f);
        assertEquals(-6f, AnalogClockAngles.minuteScaleOneBased(0L), 0.001f);
    }

    @Test public void secondScaleDrivesVisibleOuterRing() {
        assertEquals(0f, AnalogClockAngles.secondScale(0L), 0.001f);
        assertEquals(6f, AnalogClockAngles.secondScale(1000L), 0.001f);
        assertEquals(354f, AnalogClockAngles.secondScale(59000L), 0.001f);
        assertEquals(0f, AnalogClockAngles.secondScale(60000L), 0.001f);
    }
}

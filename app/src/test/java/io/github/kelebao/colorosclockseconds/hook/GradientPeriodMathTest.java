package io.github.kelebao.colorosclockseconds.hook;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** vc475：图标渐变的周期折回与线性归一化。 */
public class GradientPeriodMathTest {

    private static final float EPS = 1e-4f;

    @Test
    public void mirrorPhaseForward() {
        assertEquals(0f, GradientPeriodMath.mirrorPhase(0f, 100f), EPS);
        assertEquals(0.5f, GradientPeriodMath.mirrorPhase(50f, 100f), EPS);
        assertEquals(1f, GradientPeriodMath.mirrorPhase(100f, 100f), EPS);
    }

    @Test
    public void mirrorPhaseReflects() {
        assertEquals(0.5f, GradientPeriodMath.mirrorPhase(150f, 100f), EPS);
        assertEquals(0f, GradientPeriodMath.mirrorPhase(200f, 100f), EPS);
        assertEquals(0.5f, GradientPeriodMath.mirrorPhase(250f, 100f), EPS);
        assertEquals(0.25f, GradientPeriodMath.mirrorPhase(375f, 100f), EPS);
    }

    @Test
    public void mirrorPhaseNegative() {
        assertEquals(0.3f, GradientPeriodMath.mirrorPhase(-30f, 100f), EPS);
    }

    @Test
    public void mirrorPhaseZeroPeriodIsSafe() {
        assertEquals(0f, GradientPeriodMath.mirrorPhase(123f, 0f), EPS);
        assertEquals(0f, GradientPeriodMath.mirrorPhase(123f, -5f), EPS);
    }

    @Test
    public void linearPhaseClamps() {
        assertEquals(0f, GradientPeriodMath.linearPhase(-20f, 200f), EPS);
        assertEquals(0.5f, GradientPeriodMath.linearPhase(100f, 200f), EPS);
        assertEquals(1f, GradientPeriodMath.linearPhase(400f, 200f), EPS);
        assertEquals(0f, GradientPeriodMath.linearPhase(10f, 0f), EPS);
    }
}
